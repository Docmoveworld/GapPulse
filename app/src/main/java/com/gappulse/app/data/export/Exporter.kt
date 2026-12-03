package com.gappulse.app.data.export

import com.gappulse.app.data.repository.LedgerRepository
import com.gappulse.app.data.repository.VaultRepository
import com.gappulse.app.domain.model.Gap
import com.gappulse.app.domain.model.LedgerStats
import com.gappulse.app.domain.model.Outcome
import com.gappulse.app.domain.model.Prediction
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class ExportFormat(val mime: String, val extension: String) {
    JSON("application/json", "json"),
    MARKDOWN("text/markdown", "md"),
}

/** 1-tap offline export of the Gap Vault (gaps + mashups) and the Prediction Ledger. */
class Exporter(
    private val vault: VaultRepository,
    private val ledger: LedgerRepository,
) {

    fun suggestedFileName(format: ExportFormat): String =
        "gappulse-export-${LocalDate.now()}.${format.extension}"

    suspend fun export(format: ExportFormat): String {
        val gaps = vault.getAll()
        val predictions = ledger.getAll()
        return when (format) {
            ExportFormat.JSON -> toJson(gaps, predictions)
            ExportFormat.MARKDOWN -> toMarkdown(gaps, predictions)
        }
    }

    private fun stats(predictions: List<Prediction>) = LedgerStats(
        open = predictions.count { it.outcome == Outcome.OPEN },
        hits = predictions.count { it.outcome == Outcome.HIT },
        misses = predictions.count { it.outcome == Outcome.MISS },
        overdue = predictions.count { it.outcome == Outcome.OPEN && it.dueAt < System.currentTimeMillis() },
    )

    private fun toJson(gaps: List<Gap>, predictions: List<Prediction>): String {
        val s = stats(predictions)
        val root = JSONObject()
            .put("app", "GapPulse")
            .put("exportedAt", Instant.now().toString())
            .put("schemaVersion", 1)
            .put(
                "stats",
                JSONObject()
                    .put("gaps", gaps.count { !it.isMashup })
                    .put("mashups", gaps.count { it.isMashup })
                    .put("openBets", s.open)
                    .put("hits", s.hits)
                    .put("misses", s.misses)
                    .put("hitRatePercent", s.hitRatePercent ?: JSONObject.NULL),
            )
        val gapArray = JSONArray()
        gaps.forEach { g ->
            gapArray.put(
                JSONObject()
                    .put("id", g.id)
                    .put("type", if (g.isMashup) "mashup" else "gap")
                    .put("title", g.title)
                    .put("gapClue", g.gapClue)
                    .put("hypothesis", g.hypothesis)
                    .put("category", g.category.label)
                    .put("fundingTag", g.fundingTag ?: JSONObject.NULL)
                    .put("fitTags", JSONArray(g.tags))
                    .put("note", g.note)
                    .put("url", g.url)
                    .put("createdAt", iso(g.createdAt)),
            )
        }
        val predArray = JSONArray()
        predictions.forEach { p ->
            predArray.put(
                JSONObject()
                    .put("id", p.id)
                    .put("claim", p.claim)
                    .put("horizon", p.horizon.label)
                    .put("createdAt", iso(p.createdAt))
                    .put("dueAt", iso(p.dueAt))
                    .put("outcome", p.outcome.name)
                    .put("resolvedAt", p.resolvedAt?.let { iso(it) } ?: JSONObject.NULL)
                    .put("extendCount", p.extendCount),
            )
        }
        root.put("gaps", gapArray).put("predictions", predArray)
        return root.toString(2)
    }

    private fun toMarkdown(gaps: List<Gap>, predictions: List<Prediction>): String = buildString {
        val s = stats(predictions)
        appendLine("# GapPulse export · ${LocalDate.now()}")
        appendLine()
        appendLine("**Hit rate:** ${s.hitRatePercent?.let { "$it%" } ?: "–"} (${s.hits} hit / ${s.misses} miss) · **Open bets:** ${s.open}")
        appendLine()

        val (mashups, plain) = gaps.partition { it.isMashup }
        appendLine("## Gaps (${plain.size})")
        appendLine()
        plain.forEach { g -> gapBlock(g) }
        if (mashups.isNotEmpty()) {
            appendLine("## 2-Gap mashups (${mashups.size})")
            appendLine()
            mashups.forEach { g -> gapBlock(g) }
        }

        val (open, resolved) = predictions.partition { it.outcome == Outcome.OPEN }
        appendLine("## Active bets (${open.size})")
        appendLine()
        open.forEach { p -> appendLine("- [ ] **${p.horizon.label}** ${p.claim} _(due ${day(p.dueAt)})_") }
        appendLine()
        appendLine("## Resolved (${resolved.size})")
        appendLine()
        resolved.forEach { p ->
            val mark = if (p.outcome == Outcome.HIT) "✓ HIT" else "✗ MISS"
            appendLine("- $mark · **${p.horizon.label}** ${p.claim}")
        }
    }

    private fun StringBuilder.gapBlock(g: Gap) {
        val meta = listOfNotNull(g.category.label, g.fundingTag) + g.tags
        appendLine("### ${g.title}")
        appendLine("_${meta.joinToString(" · ")}_")
        if (g.gapClue.isNotBlank()) appendLine("- **Gap:** ${g.gapClue}")
        if (g.hypothesis.isNotBlank()) appendLine("- **Hypothesis:** ${g.hypothesis}")
        if (g.note.isNotBlank()) appendLine("- **My idea:** ${g.note}")
        if (g.url.isNotBlank()) appendLine("- ${g.url}")
        appendLine()
    }

    private fun iso(ms: Long) = Instant.ofEpochMilli(ms).toString()
    private fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}
