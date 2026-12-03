package com.gappulse.app.data.repository

import com.gappulse.app.data.local.GapDao
import com.gappulse.app.data.local.GapEntity
import com.gappulse.app.data.local.toDomain
import com.gappulse.app.domain.model.Category
import com.gappulse.app.domain.model.FitTag
import com.gappulse.app.domain.model.Gap
import com.gappulse.app.domain.model.Remix
import com.gappulse.app.domain.model.Signal
import com.gappulse.app.domain.remix.RemixGenerator
import com.gappulse.app.domain.scoring.TextUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class VaultRepository(private val dao: GapDao) {

    fun observeGaps(): Flow<List<Gap>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun getAll(): List<Gap> = dao.getAll().map { it.toDomain() }

    data class SaveResult(val gapId: Long, val alreadySaved: Boolean)

    /** GAP! from the feed. The fit tag is pre-filled from the signal's lane. */
    suspend fun saveFromSignal(signal: Signal, note: String = ""): SaveResult {
        val fit = FitTag.suggest(signal.category, signal.kind)
        val id = dao.insert(
            GapEntity(
                signalId = signal.id,
                title = signal.hook,
                gapClue = signal.gapClue,
                hypothesis = signal.hypothesis,
                category = signal.category.name,
                fundingTag = signal.fundingTag,
                tags = fit.label,
                note = note.trim(),
                isMashup = false,
                url = signal.url,
                createdAt = System.currentTimeMillis(),
            )
        )
        if (id != -1L) return SaveResult(id, alreadySaved = false)
        val existing = dao.bySignal(signal.id)
        return SaveResult(existing?.id ?: -1L, alreadySaved = true)
    }

    /** Quick 1-line capture (typed or dictated) for gaps you spot outside the feed. */
    suspend fun quickCapture(text: String, fitTags: List<FitTag>): Long {
        val clean = TextUtils.collapse(text)
        return dao.insert(
            GapEntity(
                signalId = "quick:${UUID.randomUUID()}",
                title = TextUtils.clip(clean, 90),
                gapClue = if (clean.length > 90) clean else "",
                hypothesis = "",
                category = Category.STARTUP_GAP.name,
                fundingTag = null,
                tags = fitTags.joinToString(",") { it.label },
                note = "",
                isMashup = false,
                url = "",
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun saveRemix(remix: Remix): SaveResult {
        val key = "mashup:${minOf(remix.a.id, remix.b.id)}:${maxOf(remix.a.id, remix.b.id)}"
        val tags = (remix.a.tags + remix.b.tags).filter { FitTag.fromLabel(it) != null }.distinct()
        val id = dao.insert(
            GapEntity(
                signalId = key,
                title = remix.title,
                gapClue = remix.pitch,
                hypothesis = "Mashup of: ${remix.a.title} + ${remix.b.title}",
                category = Category.STARTUP_GAP.name,
                fundingTag = null,
                tags = tags.joinToString(","),
                note = "",
                isMashup = true,
                url = remix.a.url,
                createdAt = System.currentTimeMillis(),
            )
        )
        return SaveResult(id, alreadySaved = id == -1L)
    }

    /** Remix suggestions for feed cards, snapshotted when the feed refreshes. */
    suspend fun remixSuggestions(max: Int): List<Remix> {
        val gaps = dao.getAll().map { it.toDomain() }.filterNot { it.isMashup }
        return RemixGenerator.pairs(gaps, max).map { (a, b) -> RemixGenerator.remix(a, b) }
    }

    suspend fun updateNote(id: Long, note: String) = dao.updateNote(id, note.trim().take(140))

    suspend fun setTags(id: Long, tags: List<String>) = dao.updateTags(id, tags.joinToString(","))

    suspend fun delete(id: Long) = dao.delete(id)
}
