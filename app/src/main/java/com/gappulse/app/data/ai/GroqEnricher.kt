package com.gappulse.app.data.ai

import com.gappulse.app.data.local.SignalEntity
import com.gappulse.app.data.local.UserPrefs
import com.gappulse.app.data.remote.HttpClient
import com.gappulse.app.data.remote.HttpException
import com.gappulse.app.domain.scoring.TextUtils
import com.gappulse.app.util.AppLog
import org.json.JSONArray
import org.json.JSONObject

/**
 * AI mode: rewrites cards with a free Groq LLM (OpenAI-compatible Chat Completions API).
 *
 *  - Batches up to [BATCH_SIZE] cards per request to stay inside the free daily limits.
 *  - Asks for strict JSON and only facts found in the given text (no invented names or numbers).
 *  - Falls back across models if one is retired; falls back to the offline rules if Groq fails.
 *  - The key lives only in this phone's SharedPreferences and is sent only to api.groq.com.
 */
class GroqEnricher(
    private val http: HttpClient,
    private val prefs: UserPrefs,
) {
    data class Enrichment(val summary: String, val gap: String, val angle: String, val twist: String)

    fun isConfigured(): Boolean = prefs.groqApiKey.value.isNotBlank()

    /** Returns enrichments keyed by signal id. Items the model skipped are simply absent. */
    suspend fun enrich(items: List<SignalEntity>): Map<String, Enrichment> {
        if (items.isEmpty() || !isConfigured()) return emptyMap()
        val out = HashMap<String, Enrichment>()
        for (batch in items.chunked(BATCH_SIZE)) {
            val idByRef = batch.mapIndexed { i, s -> "c${i + 1}" to s.id }.toMap()
            val content = chat(SYSTEM_PROMPT, userPrompt(batch), maxTokens = 260 * batch.size + 200)
            val parsed = parse(content)
            for ((ref, e) in parsed) {
                val id = idByRef[ref] ?: continue
                out[id] = e
            }
            AppLog.i("ai_batch_done", "asked" to batch.size, "got" to parsed.size)
        }
        return out
    }

    /** Tiny request to check the key and model from Settings. Returns the model that answered. */
    suspend fun test(): String {
        val reply = chat(
            "Reply with exactly: OK",
            "Say OK.",
            maxTokens = 50,
            json = false,
        )
        return "${lastModelUsed ?: "?"} replied: ${TextUtils.clip(reply, 40)}"
    }

    @Volatile
    private var lastModelUsed: String? = null

    private fun isReasoningModel(model: String): Boolean =
        model.startsWith("openai/gpt-oss") || "qwen3" in model || "deepseek-r1" in model

    private fun candidateModels(): List<String> =
        (listOf(prefs.groqModel.value.trim()) + DEFAULT_MODELS).filter { it.isNotBlank() }.distinct()

    /**
     * One chat call, trying each candidate model until one works.
     * Rate limits and auth errors are rethrown at once so the caller can pause AI mode.
     */
    private suspend fun chat(system: String, user: String, maxTokens: Int, json: Boolean = true): String {
        val key = prefs.groqApiKey.value
        var lastError: Exception? = null
        modelLoop@ for (model in candidateModels()) {
            var useJsonMode = json
            var attempt = 0
            while (attempt < 2) {
                attempt++
                try {
                    val thinking = isReasoningModel(model)
                    val body = JSONObject()
                        .put("model", model)
                        .put("temperature", 0.3)
                        // Reasoning models spend tokens "thinking" before answering: give them headroom.
                        .put("max_completion_tokens", if (thinking) maxTokens + REASONING_HEADROOM else maxTokens)
                        .put(
                            "messages",
                            JSONArray()
                                .put(JSONObject().put("role", "system").put("content", system))
                                .put(JSONObject().put("role", "user").put("content", user)),
                        )
                    if (useJsonMode) body.put("response_format", JSONObject().put("type", "json_object"))
                    if (model.startsWith("openai/gpt-oss")) {
                        // Keep thinking short and out of the reply (Groq's gpt-oss controls).
                        body.put("reasoning_effort", "low")
                        body.put("include_reasoning", false)
                    }

                    val response = http.postJson(
                        url = ENDPOINT,
                        json = body.toString(),
                        headers = mapOf("Authorization" to "Bearer $key", "Accept" to "application/json"),
                    )
                    val text = JSONObject(response)
                        .optJSONArray("choices")?.optJSONObject(0)
                        ?.optJSONObject("message")?.optString("content", "")
                        .orEmpty()
                    if (text.isBlank()) {
                        // Usually a reasoning model that ran out of tokens: try the next model.
                        lastError = IllegalStateException("Empty reply from $model")
                        AppLog.w("ai_empty_reply", null, "model" to model)
                        continue@modelLoop
                    }
                    lastModelUsed = model
                    return text
                } catch (e: HttpException) {
                    lastError = e
                    if (e.rateLimited || e.code == 401 || e.code == 403) throw e
                    val err = e.errorBody.orEmpty().lowercase()
                    val modelGone = e.code == 404 ||
                        ("model" in err && ("not found" in err || "decommission" in err || "does not exist" in err))
                    if (modelGone) {
                        AppLog.w("ai_model_unavailable", e, "model" to model)
                        continue@modelLoop
                    }
                    if (e.code == 400 && useJsonMode) {
                        useJsonMode = false // this model may not support JSON mode: retry once without it
                        continue
                    }
                    throw e
                }
            }
        }
        throw lastError ?: IllegalStateException("No Groq model available")
    }

    private fun userPrompt(batch: List<SignalEntity>): String = buildString {
        appendLine("Rewrite these ${batch.size} cards. Return JSON: {\"items\":[{\"ref\":...,\"summary\":...,\"gap\":...,\"angle\":...,\"twist\":...}]}")
        appendLine()
        batch.forEachIndexed { i, s ->
            val text = s.body.ifBlank { s.summary }.ifBlank { s.gapClue }
            appendLine("ref: c${i + 1}")
            appendLine("lane: ${s.category}")
            appendLine("title: ${TextUtils.clip(s.title, 200)}")
            s.fundingTag?.let { appendLine("funding: $it") }
            appendLine("text: ${TextUtils.clip(text, 900)}")
            appendLine()
        }
    }

    companion object {
        /** Tolerant JSON parsing: accepts {"items":[...]} or a bare array, with stray text around it. */
        fun parse(content: String): Map<String, Enrichment> {
            val trimmed = content.trim()
            val array: JSONArray? = runCatching {
                val start = trimmed.indexOfFirst { it == '{' || it == '[' }
                val end = maxOf(trimmed.lastIndexOf('}'), trimmed.lastIndexOf(']'))
                val json = trimmed.substring(start, end + 1)
                if (json.startsWith("[")) JSONArray(json) else JSONObject(json).optJSONArray("items")
            }.getOrNull()
            if (array == null) return emptyMap()

            val out = HashMap<String, Enrichment>()
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val ref = o.optString("ref", "").trim()
                val summary = clean(o.optString("summary", ""), 520)
                val gap = clean(o.optString("gap", ""), 220)
                val angle = clean(o.optString("angle", ""), 200)
                val twist = clean(o.optString("twist", ""), 220)
                if (ref.isBlank() || summary.length < 40 || gap.isBlank()) continue
                out[ref] = Enrichment(summary, gap, angle, twist)
            }
            return out
        }

        private fun clean(s: String, max: Int): String =
            TextUtils.clip(s.replace("**", "").replace(Regex("^[-•*]\\s*"), "").trim(), max)

        const val ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
        const val BATCH_SIZE = 6
        /** Extra completion tokens for models that reason before answering. */
        const val REASONING_HEADROOM = 1500

        /** Tried in order (after any model set in Settings). Production models on Groq as of Dec 2026. */
        val DEFAULT_MODELS = listOf(
            "llama-3.3-70b-versatile",
            "openai/gpt-oss-120b",
            "llama-3.1-8b-instant",
        )

        private val SYSTEM_PROMPT = """
            You write cards for GapPulse, a deep-tech news app for a solo startup founder.
            For each card you get a title and source text. Use ONLY facts in that text.
            Never invent names, numbers, dates, funding amounts or quotes. If the text is thin, say less.

            For each card return:
            - summary: Inshorts style, 50-65 words, plain English, what happened and why it matters. No hype.
            - gap: one sentence (max 30 words) naming the bottleneck, missing tool or unsolved problem the text points to.
            - angle: one sentence (max 25 words) with a concrete startup or product idea that attacks that gap.
            - twist: one sentence (max 30 words) starting "In 12 months" on where the opportunity moves if the trend holds.

            Respond with JSON only, exactly: {"items":[{"ref":"c1","summary":"...","gap":"...","angle":"...","twist":"..."}]}
            Keep the same ref values you were given.
        """.trimIndent()
    }
}
