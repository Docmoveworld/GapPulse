package com.gappulse.app.domain.scoring

import com.gappulse.app.domain.model.Category
import com.gappulse.app.domain.model.RawSignal
import com.gappulse.app.domain.model.ScoredSignal
import com.gappulse.app.domain.model.SourceKind
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Fully local, deterministic scoring. No paid APIs, no network, no ML runtime.
 *
 *  - Velocity: engagement per hour with age decay (0..100)
 *  - Novelty: 1 - max Jaccard overlap with recent signals + frontier-term bonus (0..100)
 *  - Gap score: weighted friction cues ("bottleneck", "no existing", "is there a"...) (0..100)
 *  - Summariser: extractive; the sentence with the strongest friction cue becomes the gap clue
 *  - Funding tag: "$34M Series A" style extraction for market signals
 *  - Hypothesis + 12-Month Gap Twist: short templates filled with topic and bottleneck
 */
class ScoringEngine(private val clock: () -> Long = { System.currentTimeMillis() }) {

    fun score(raw: RawSignal, recentTokenSets: List<Set<String>>): ScoredSignal {
        val title = TextUtils.collapse(raw.title)
        val body = TextUtils.collapse(raw.rawText)
        val lower = "$title. $body".lowercase()

        val velocity = velocity(raw.engagement, raw.publishedAtMillis)
        val novelty = novelty(TextUtils.tokens("$title $body".take(400)).toSet(), recentTokenSets, lower)

        val gap = extractGap(title, body)
        val gapScore = gapScore(gap.totalWeight, title)
        val funding = FundingExtractor.extract("$title. $body")
        val category = categorize(raw.kind, lower, raw.tags, title, gapScore, funding != null)
        val topic = TextUtils.topic(title).ifBlank { TextUtils.topic(body) }.ifBlank { "this space" }

        val score = ((velocity * 45 + novelty * 30 + gapScore * 25) / 100.0).roundToInt()

        return ScoredSignal(
            raw = raw,
            dedupKey = dedupKey(raw),
            category = category,
            hook = TextUtils.clip(title, 90),
            summary = summarize(title, body),
            body = TextUtils.clip(body, 2500),
            gapClue = TextUtils.clip(gap.sentence, 150),
            hypothesis = TextUtils.clip(hypothesis(category, topic, gap.cue), 120),
            twist = TextUtils.clip(twist(category, topic), 140),
            fundingTag = funding,
            sector = SectorExtractor.extract(lower, raw.tags),
            velocity = velocity,
            novelty = novelty,
            gapScore = gapScore,
            score = score,
            simhash = SimHash.of(title),
        )
    }

    /**
     * Inshorts-style summary: whole leading sentences until ~45-70 words.
     * Extractive only, so it never invents facts.
     */
    fun summarize(title: String, body: String, targetWords: Int = 45, maxWords: Int = 70): String {
        val out = StringBuilder()
        var words = 0
        for (sentence in TextUtils.sentences(body)) {
            if (sentence.equals(title, ignoreCase = true)) continue
            val count = sentence.split(' ').size
            if (words > 0 && words + count > maxWords) break
            if (out.isNotEmpty()) out.append(' ')
            out.append(sentence)
            words += count
            if (words >= targetWords) break
        }
        return TextUtils.clip(out.toString(), 480)
    }

    fun velocity(engagement: Int, publishedAtMillis: Long): Int {
        val ageHours = max(1.0, (clock() - publishedAtMillis) / 3_600_000.0)
        val v = if (engagement > 0) {
            val rate = engagement / ageHours.pow(0.8)
            100.0 * (1.0 - exp(-rate / 4.0))
        } else {
            // Papers, patents and blog posts have no engagement metric: freshness is the signal.
            80.0 * exp(-ageHours / 96.0)
        }
        return v.roundToInt().coerceIn(0, 100)
    }

    fun novelty(tokens: Set<String>, recent: List<Set<String>>, lowerText: String): Int {
        val maxOverlap = recent.maxOfOrNull { TextUtils.jaccard(tokens, it) } ?: 0.0
        val frontierBonus = FRONTIER_TERMS.count { it in lowerText }.coerceAtMost(4) * 5
        return ((1.0 - maxOverlap) * 80.0 + frontierBonus).roundToInt().coerceIn(0, 100)
    }

    data class GapExtraction(val sentence: String, val cue: String?, val totalWeight: Int)

    fun extractGap(title: String, body: String): GapExtraction {
        val sentences = TextUtils.sentences(body).ifEmpty { listOf(title) }
        var bestSentence = sentences.first()
        var bestWeight = 0
        var bestCue: String? = null
        var total = 0
        for (sentence in sentences.take(25)) {
            val lower = sentence.lowercase()
            var weight = 0
            var firstCue: String? = null
            for ((cue, w) in FRICTION_CUES) {
                if (cue in lower) {
                    weight += w
                    if (firstCue == null) firstCue = cue
                }
            }
            total += weight
            if (weight > bestWeight) {
                bestWeight = weight
                bestSentence = sentence
                bestCue = firstCue
            }
        }
        val titleLower = title.lowercase()
        val titleCue = FRICTION_CUES.keys.firstOrNull { it in titleLower }
        if (titleCue != null) total += FRICTION_CUES.getValue(titleCue)
        return GapExtraction(bestSentence, bestCue ?: titleCue, total)
    }

    fun gapScore(totalWeight: Int, title: String): Int {
        val askBonus = if (title.lowercase().startsWith("ask hn")) 25 else 0
        return (totalWeight * 10 + askBonus).coerceIn(0, 100)
    }

    fun categorize(
        kind: SourceKind,
        lowerText: String,
        tags: List<String>,
        title: String,
        gapScore: Int,
        hasFunding: Boolean,
    ): Category {
        val tagText = tags.joinToString(" ").lowercase()
        fun hits(terms: List<String>) = terms.count { it in lowerText || it in tagText }
        return when {
            kind == SourceKind.PATENT -> Category.PATENT
            kind == SourceKind.MARKET || hasFunding -> Category.MARKET
            hits(QUANTUM_TERMS) >= 1 -> Category.QUANTUM_AI
            kind == SourceKind.FORUM -> Category.FORUM
            hits(DEFENSE_TERMS) >= 2 -> Category.DEFENSE_AI
            hits(CUSTOMER_TERMS) >= 1 -> Category.CUSTOMER_AI
            // High-gap items stay in their topic lane; the GAPS filter surfaces them by gapScore.
            // STARTUP_GAP is reserved for saved mashups.
            else -> Category.AI_CODE
        }
    }

    fun hypothesis(category: Category, topic: String, cue: String?): String {
        val pain = cue?.let { CUE_LABELS[it] ?: it }
        return when {
            pain == null -> "Watch $topic: first team to package it for non-experts wins."
            category == Category.QUANTUM_AI -> "Build the tooling layer that fixes $pain in $topic."
            category == Category.MARKET -> "Capital is flowing into $topic; sell the fix for $pain to the winners."
            category == Category.PATENT -> "This filing points at $pain in $topic. A design-around is a product."
            category == Category.FORUM -> "Builders are stuck on $pain in $topic. Ship the tool they keep asking for."
            category == Category.DEFENSE_AI -> "Dual-use angle: solve $pain in $topic for civilian buyers first."
            category == Category.CUSTOMER_AI -> "Support teams hit $pain with $topic. A narrow fix sells fast."
            category == Category.STARTUP_GAP -> "People want $topic. A focused product fixing $pain is open."
            else -> "A dev tool that removes $pain from $topic could own this niche."
        }
    }

    /** The "12-Month Gap Twist": where the opportunity moves next if the trend holds. */
    fun twist(category: Category, topic: String): String = when (category) {
        Category.QUANTUM_AI -> "In 12 months: error rates fall and the gap shifts from hardware to $topic software and talent."
        Category.AI_CODE -> "In 12 months: models commoditise $topic. The gap moves to evals, trust and integration."
        Category.CUSTOMER_AI -> "In 12 months: agents handle tier-1 tickets. The gap moves to escalation quality and audit logs."
        Category.DEFENSE_AI -> "In 12 months: procurement opens to startups. The gap moves to edge deployment and auditability of $topic."
        Category.MARKET -> "In 12 months: this round funds copycats. The gap moves to picks-and-shovels for $topic."
        Category.PATENT -> "In 12 months: once this filing is public knowledge, design-arounds for $topic become the opportunity."
        Category.FORUM -> "In 12 months: if nobody ships a fix, this $topic pain point becomes a paid tool."
        Category.STARTUP_GAP -> "In 12 months: the first fix for $topic gets copied. Distribution decides the winner."
    }

    companion object {
        fun dedupKey(raw: RawSignal): String =
            "${raw.source.lowercase()}:${raw.sourceId.lowercase().trim()}"

        /** Friction / bottleneck cues and their weights. Substring match on lowercase text. */
        val FRICTION_CUES: Map<String, Int> = linkedMapOf(
            "bottleneck" to 3,
            "no existing" to 3,
            "open problem" to 3,
            "remains open" to 3,
            "unsolved" to 3,
            "not scalable" to 3,
            "is there a" to 2,
            "is there any" to 2,
            "lack of" to 2,
            "lacks" to 2,
            "limited by" to 2,
            "limitation" to 2,
            "costly" to 2,
            "expensive" to 2,
            "fails to" to 2,
            "hard to" to 2,
            "error-prone" to 2,
            "brittle" to 2,
            "unreliable" to 2,
            "overhead" to 2,
            "barrier" to 2,
            "decoherence" to 2,
            "hallucinat" to 2,
            "struggle" to 2,
            "pain point" to 2,
            "frustrat" to 2,
            "workaround" to 2,
            "scalability" to 2,
            "challenge" to 1,
            "difficult" to 1,
            "slow" to 1,
            "latency" to 1,
            "noisy" to 1,
            "manual" to 1,
            "missing" to 1,
            "trade-off" to 1,
            "tradeoff" to 1,
            "debugging" to 1,
        )

        /** Short human labels for cues, used in the one-line hypothesis. */
        private val CUE_LABELS = mapOf(
            "bottleneck" to "the bottleneck",
            "no existing" to "the missing tool",
            "open problem" to "the open problem",
            "remains open" to "the open problem",
            "unsolved" to "the unsolved part",
            "not scalable" to "scaling",
            "is there a" to "the missing tool",
            "is there any" to "the missing tool",
            "lack of" to "the missing piece",
            "lacks" to "the missing piece",
            "limited by" to "the limit",
            "limitation" to "the limit",
            "costly" to "the cost",
            "expensive" to "the cost",
            "fails to" to "the failure mode",
            "hard to" to "the hard part",
            "error-prone" to "the errors",
            "brittle" to "brittleness",
            "unreliable" to "unreliability",
            "overhead" to "the overhead",
            "barrier" to "the barrier",
            "decoherence" to "decoherence",
            "hallucinat" to "hallucinations",
            "struggle" to "the struggle",
            "pain point" to "the pain point",
            "frustrat" to "the frustration",
            "workaround" to "the workarounds",
            "scalability" to "scaling",
            "challenge" to "the challenge",
            "difficult" to "the hard part",
            "slow" to "slowness",
            "latency" to "latency",
            "noisy" to "noise",
            "manual" to "manual work",
            "missing" to "the missing piece",
            "trade-off" to "the trade-off",
            "tradeoff" to "the trade-off",
            "debugging" to "debugging pain",
        )

        val QUANTUM_TERMS = listOf(
            "quantum", "qubit", "quant-ph", "entanglement", "superconducting qubit", "photonic", "annealing",
        )

        val DEFENSE_TERMS = listOf(
            "defense", "defence", "military", "pentagon", "dod", "warfare", "drone", "battlefield",
            "army", "navy", "air force", "missile", "darpa", "autonomous weapon", "nato",
        )

        val CUSTOMER_TERMS = listOf(
            "customer support", "customer service", "contact center", "contact centre", "call center",
            "helpdesk", "help desk", "customer experience", "support ticket", "chatbot",
        )

        val FRONTIER_TERMS = listOf(
            "quantum", "agent", "agentic", "neuromorphic", "photonic", "diffusion", "world model",
            "reasoning", "robot", "fusion", "battery", "materials", "protein", "chip", "compiler",
        )
    }
}

/** Assigns one sector tag from keywords. First match in priority order wins. */
object SectorExtractor {

    private val SECTORS: List<Pair<String, List<String>>> = listOf(
        "Quantum" to listOf("quantum", "qubit", "quant-ph"),
        "Defense" to listOf("defense", "defence", "military", "pentagon", "warfare", "battlefield"),
        "Chips" to listOf("chip", "semiconductor", "gpu", "asic", "fpga", "silicon", "fab "),
        "Robotics" to listOf("robot", "drone", "autonomous vehicle", "humanoid", "lidar"),
        "Customer AI" to listOf("customer support", "contact center", "contact centre", "helpdesk", "customer service"),
        "Security" to listOf("security", "vulnerability", "exploit", "malware", "cs.cr", "privacy"),
        "Fintech" to listOf("fintech", "bank", "payments", "bookkeeping", "invoice", "insurance", "lending"),
        "Biotech" to listOf("protein", "drug", "biotech", "genom", "clinical", "molecule"),
        "Energy" to listOf("battery", "fusion", "solar", "grid", "energy storage", "nuclear"),
        "AI Agents" to listOf("agent", "agentic", "autonomous ai", "tool-call", "tool call"),
        "LLM Infra" to listOf("llm", "inference", "embedding", "vector", " rag ", "retrieval", "fine-tun", "transformer"),
        "DevTools" to listOf("compiler", "debugg", " ci ", "developer", " ide ", "sdk", "testing", "devtool"),
    )

    fun extract(lowerText: String, tags: List<String>): String? {
        val hay = lowerText + " " + tags.joinToString(" ").lowercase()
        return SECTORS.firstOrNull { (_, words) -> words.any { it in hay } }?.first
    }
}

/** Pulls "$34M Series A" / "$16.5M Seed" style tags out of free text. */
object FundingExtractor {

    private val AMOUNT = Regex(
        """${'$'}\s?(\d{1,4}(?:\.\d{1,2})?)\s?(million|billion|mn|bn|m|b)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val ROUND = Regex(
        """\b(pre-seed|seed|series [a-h]|growth round|bridge round)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val RAISE_WORDS = listOf("raise", "raised", "raises", "funding", "round", "led by", "investment")

    fun extract(text: String): String? {
        val amount = AMOUNT.find(text) ?: return null
        val number = amount.groupValues[1]
        val unit = when (amount.groupValues[2].lowercase()) {
            "billion", "bn", "b" -> "B"
            else -> "M"
        }
        val round = ROUND.find(text)?.value?.let { normaliseRound(it) }
        val lower = text.lowercase()
        return when {
            round != null -> "$$number$unit $round"
            RAISE_WORDS.any { it in lower } -> "$$number$unit raise"
            else -> null
        }
    }

    private fun normaliseRound(raw: String): String {
        val r = raw.lowercase()
        return when {
            r == "pre-seed" -> "Pre-Seed"
            r == "seed" -> "Seed"
            r.startsWith("series ") -> "Series " + r.removePrefix("series ").uppercase()
            r.startsWith("growth") -> "Growth"
            else -> "Bridge"
        }
    }
}
