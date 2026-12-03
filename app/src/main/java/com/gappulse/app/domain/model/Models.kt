package com.gappulse.app.domain.model

/** What kind of source produced a signal. Drives default categorisation. */
enum class SourceKind { PAPER, CODE, FORUM, PATENT, MARKET, NEWS, SAMPLE }

/** Card category. Each maps to one semantic accent colour in the UI. */
enum class Category(val label: String) {
    QUANTUM_AI("QUANTUM-AI"),
    AI_CODE("AI/CODE"),
    CUSTOMER_AI("CUSTOMER AI"),
    DEFENSE_AI("DEFENSE AI"),
    MARKET("MARKET"),
    PATENT("PATENT"),
    FORUM("FORUM"),
    STARTUP_GAP("STARTUP GAP"),
}

enum class FeedFilter(val label: String, val categories: Set<Category>, val minGap: Int) {
    ALL("ALL", Category.entries.toSet(), 0),
    QUANTUM_AI("QUANTUM-AI", setOf(Category.QUANTUM_AI), 0),
    AI_CODE("AI/CODE", setOf(Category.AI_CODE, Category.CUSTOMER_AI, Category.DEFENSE_AI), 0),
    MARKET("MARKET", setOf(Category.MARKET), 0),
    PATENTS("PATENTS", setOf(Category.PATENT), 0),
    FORUMS("FORUMS", setOf(Category.FORUM), 0),
    GAPS("GAPS", Category.entries.toSet(), 50),
}

enum class SignalStatus { NEW, SKIPPED, GAPPED, PREDICTED }

enum class Horizon(val label: String, val months: Long) {
    M3("3M", 3),
    M6("6M", 6),
    Y1("1Y", 12),
}

enum class Outcome { OPEN, HIT, MISS }

/** Personal domain / fit tags for a solo founder's thesis areas. */
enum class FitTag(val label: String) {
    AI_AGENTS("AI/Agents"),
    QUANTUM("Quantum"),
    DEVTOOL("DevTool"),
    MARKET_INFRA("Market/Infra"),
    ;

    companion object {
        fun fromLabel(label: String): FitTag? = entries.firstOrNull { it.label == label }

        /** Default fit for a freshly saved gap; the user can change it in the Vault. */
        fun suggest(category: Category, kind: SourceKind): FitTag = when {
            category == Category.QUANTUM_AI -> QUANTUM
            category == Category.MARKET || category == Category.PATENT || category == Category.DEFENSE_AI -> MARKET_INFRA
            kind == SourceKind.CODE || category == Category.FORUM -> DEVTOOL
            else -> AI_AGENTS
        }
    }
}

/** Why a sync started. Decides which cooldowns apply. */
enum class SyncTrigger { LAUNCH, MANUAL, BACKGROUND }

/** Per-source health, persisted so pauses and cooldowns survive restarts. */
data class SourceHealth(
    val name: String,
    val enabled: Boolean,
    val lastSuccessAt: Long,
    val lastAttemptAt: Long,
    val pausedUntil: Long,
    val consecutiveFailures: Int,
    val lastError: String?,
)

enum class ContrastMode { CALM, HIGH }

enum class ReadingMode { SCANNABLE, COMPACT }

/**
 * Unified Signal Object produced by every ingestion source
 * (arXiv, GitHub, Hacker News, patents, market RSS, sample fixtures).
 */
data class RawSignal(
    val source: String,
    val kind: SourceKind,
    val sourceId: String,
    val title: String,
    val rawText: String,
    val url: String,
    val tags: List<String>,
    /** Stars, points, comments... 0 when the source has no engagement metric. */
    val engagement: Int,
    val publishedAtMillis: Long,
    /** Header picture for the card (https only). null = gradient header. */
    val imageUrl: String? = null,
)

/** Output of the scoring engine, ready to persist. */
data class ScoredSignal(
    val raw: RawSignal,
    val dedupKey: String,
    val category: Category,
    val hook: String,
    /** Inshorts-style ~60-word extractive summary. */
    val summary: String,
    /** Longer cleaned text for the detail page. */
    val body: String,
    val gapClue: String,
    val hypothesis: String,
    val twist: String,
    val fundingTag: String?,
    val sector: String?,
    val velocity: Int,
    val novelty: Int,
    val gapScore: Int,
    val score: Int,
    val simhash: Long,
)

data class Signal(
    val id: String,
    val source: String,
    val kind: SourceKind,
    val category: Category,
    /** Full original title (the detail page). */
    val title: String,
    /** Short title for the card. */
    val hook: String,
    val summary: String,
    val body: String,
    val imageUrl: String?,
    val gapClue: String,
    val hypothesis: String,
    /** The "12-Month Gap Twist", revealed on tap. */
    val twist: String,
    /** e.g. "$34M Series A". */
    val fundingTag: String?,
    /** e.g. "Chips", "Robotics", "Fintech". */
    val sector: String?,
    val url: String,
    val tags: List<String>,
    val velocity: Int,
    val novelty: Int,
    val gapScore: Int,
    val score: Int,
    val publishedAt: Long,
    val status: SignalStatus,
    /** Written by the AI (Groq) rather than the offline rules. */
    val aiEnriched: Boolean = false,
)

data class Gap(
    val id: Long,
    val signalId: String?,
    val title: String,
    val gapClue: String,
    val hypothesis: String,
    val category: Category,
    val fundingTag: String?,
    val tags: List<String>,
    val note: String,
    val isMashup: Boolean,
    val url: String,
    val createdAt: Long,
)

data class Prediction(
    val id: Long,
    val signalId: String?,
    val claim: String,
    val horizon: Horizon,
    val createdAt: Long,
    val dueAt: Long,
    val outcome: Outcome,
    val resolvedAt: Long?,
    val extendCount: Int,
)

data class Remix(
    val a: Gap,
    val b: Gap,
    val title: String,
    val pitch: String,
    /** Ready-to-paste prompt for any AI assistant. */
    val prompt: String,
)

data class LedgerStats(val open: Int, val hits: Int, val misses: Int, val overdue: Int) {
    val resolved: Int get() = hits + misses
    /** null until at least one bet is resolved. */
    val hitRatePercent: Int? get() = if (resolved == 0) null else (hits * 100) / resolved
}

sealed interface SyncStatus {
    data class Idle(val lastSyncAt: Long) : SyncStatus
    data object Running : SyncStatus
    data class Done(val at: Long, val newCount: Int, val failedSources: List<String>) : SyncStatus
    data class Failed(val at: Long, val message: String) : SyncStatus
}

data class SyncOutcome(
    val newCount: Int,
    val failedSources: List<String>,
    /** Sources actually contacted this run. */
    val totalSources: Int,
    /** True when another sync was already running. */
    val skipped: Boolean = false,
    /** Skipped because of the 30-minute manual cooldown. */
    val cooledDown: List<String> = emptyList(),
    /** Skipped because the source is paused after throttling or repeated errors. */
    val paused: List<String> = emptyList(),
) {
    val allFailed: Boolean get() = !skipped && totalSources > 0 && failedSources.size == totalSources
    val nothingToDo: Boolean get() = !skipped && totalSources == 0
}
