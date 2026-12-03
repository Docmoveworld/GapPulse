package com.gappulse.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.gappulse.app.domain.model.Category
import com.gappulse.app.domain.model.Gap
import com.gappulse.app.domain.model.Horizon
import com.gappulse.app.domain.model.Outcome
import com.gappulse.app.domain.model.Prediction
import com.gappulse.app.domain.model.ScoredSignal
import com.gappulse.app.domain.model.Signal
import com.gappulse.app.domain.model.SignalStatus
import com.gappulse.app.domain.model.SourceKind

/**
 * Every signal type lives in one table, separated by [category] / [kind]:
 * quantum-AI, AI/code, customer AI, defense AI, market/funding, patents, forum pain points.
 */
@Entity(
    tableName = "signals",
    indices = [Index("score"), Index("status"), Index("category"), Index("fetchedAt")],
)
data class SignalEntity(
    /** Dedup key: "<source>:<sourceId>". Idempotent inserts rely on this. */
    @PrimaryKey val id: String,
    val source: String,
    val kind: String,
    val category: String,
    val title: String,
    val hook: String,
    @ColumnInfo(defaultValue = "") val summary: String,
    @ColumnInfo(defaultValue = "") val body: String,
    val imageUrl: String?,
    val gapClue: String,
    val hypothesis: String,
    val twist: String,
    val fundingTag: String?,
    val sector: String?,
    val url: String,
    val tags: String,
    val engagement: Int,
    val publishedAt: Long,
    val fetchedAt: Long,
    val velocity: Int,
    val novelty: Int,
    val gapScore: Int,
    val score: Int,
    val simhash: Long,
    val status: String = SignalStatus.NEW.name,
    val actedAt: Long? = null,
    /** True once Groq AI has rewritten summary / gap / angle / twist. */
    @ColumnInfo(defaultValue = "0") val aiEnriched: Boolean = false,
)

/** Saved gaps and saved 2-gap mashups. [signalId] is unique so saving twice is a no-op. */
@Entity(
    tableName = "gaps",
    indices = [Index(value = ["signalId"], unique = true)],
)
data class GapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val signalId: String?,
    val title: String,
    val gapClue: String,
    val hypothesis: String,
    val category: String,
    val fundingTag: String?,
    val tags: String,
    /** The 1-line startup idea note. */
    val note: String,
    val isMashup: Boolean,
    val url: String,
    val createdAt: Long,
)

@Entity(tableName = "predictions", indices = [Index("outcome"), Index("dueAt")])
data class PredictionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val signalId: String?,
    val claim: String,
    val horizon: String,
    val createdAt: Long,
    val dueAt: Long,
    val outcome: String = Outcome.OPEN.name,
    val resolvedAt: Long? = null,
    val extendCount: Int = 0,
)

/** Light projection used for dedup + novelty, so we never load full rows for it. */
data class Fingerprint(val id: String, val title: String, val simhash: Long)

// ---- mappers ----

private fun String.toTagList(): List<String> = split(',').map { it.trim() }.filter { it.isNotEmpty() }

private inline fun <reified T : Enum<T>> safeEnum(name: String, fallback: T): T =
    runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)

fun SignalEntity.toDomain() = Signal(
    id = id,
    source = source,
    kind = safeEnum(kind, SourceKind.NEWS),
    category = safeEnum(category, Category.AI_CODE),
    title = title,
    hook = hook,
    summary = summary,
    body = body,
    imageUrl = imageUrl,
    gapClue = gapClue,
    hypothesis = hypothesis,
    twist = twist,
    fundingTag = fundingTag,
    sector = sector,
    url = url,
    tags = tags.toTagList(),
    velocity = velocity,
    novelty = novelty,
    gapScore = gapScore,
    score = score,
    publishedAt = publishedAt,
    status = safeEnum(status, SignalStatus.NEW),
    aiEnriched = aiEnriched,
)

fun ScoredSignal.toEntity(fetchedAt: Long) = SignalEntity(
    id = dedupKey,
    source = raw.source,
    kind = raw.kind.name,
    category = category.name,
    title = raw.title,
    hook = hook,
    summary = summary,
    body = body,
    imageUrl = raw.imageUrl?.takeIf { it.startsWith("https://") },
    gapClue = gapClue,
    hypothesis = hypothesis,
    twist = twist,
    fundingTag = fundingTag,
    sector = sector,
    url = raw.url,
    tags = raw.tags.take(8).joinToString(",") { it.replace(",", " ") },
    engagement = raw.engagement,
    publishedAt = raw.publishedAtMillis,
    fetchedAt = fetchedAt,
    velocity = velocity,
    novelty = novelty,
    gapScore = gapScore,
    score = score,
    simhash = simhash,
)

fun GapEntity.toDomain() = Gap(
    id = id,
    signalId = signalId,
    title = title,
    gapClue = gapClue,
    hypothesis = hypothesis,
    category = safeEnum(category, Category.STARTUP_GAP),
    fundingTag = fundingTag,
    tags = tags.toTagList(),
    note = note,
    isMashup = isMashup,
    url = url,
    createdAt = createdAt,
)

fun PredictionEntity.toDomain() = Prediction(
    id = id,
    signalId = signalId,
    claim = claim,
    horizon = safeEnum(horizon, Horizon.M6),
    createdAt = createdAt,
    dueAt = dueAt,
    outcome = safeEnum(outcome, Outcome.OPEN),
    resolvedAt = resolvedAt,
    extendCount = extendCount,
)
