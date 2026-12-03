package com.gappulse.app.data.repository

import com.gappulse.app.data.local.PredictionDao
import com.gappulse.app.data.local.PredictionEntity
import com.gappulse.app.data.local.toDomain
import com.gappulse.app.domain.model.Horizon
import com.gappulse.app.domain.model.Outcome
import com.gappulse.app.domain.model.Prediction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId

class LedgerRepository(private val dao: PredictionDao) {

    fun observe(): Flow<List<Prediction>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun getAll(): List<Prediction> = dao.getAll().map { it.toDomain() }

    suspend fun add(claim: String, horizon: Horizon, signalId: String?): Long {
        val now = System.currentTimeMillis()
        return dao.insert(
            PredictionEntity(
                signalId = signalId,
                claim = claim.trim().take(200),
                horizon = horizon.name,
                createdAt = now,
                dueAt = plusMonths(now, horizon.months),
            )
        )
    }

    suspend fun resolve(id: Long, hit: Boolean) {
        dao.resolve(id, if (hit) Outcome.HIT.name else Outcome.MISS.name, System.currentTimeMillis())
    }

    /** Pushes the due date out by the bet's own horizon, counted from today or the old due date. */
    suspend fun extend(id: Long) {
        val p = dao.get(id) ?: return
        val horizon = runCatching { Horizon.valueOf(p.horizon) }.getOrDefault(Horizon.M3)
        val base = maxOf(p.dueAt, System.currentTimeMillis())
        dao.extend(id, plusMonths(base, horizon.months))
    }

    private fun plusMonths(epochMillis: Long, months: Long): Long =
        Instant.ofEpochMilli(epochMillis)
            .atZone(ZoneId.systemDefault())
            .plusMonths(months)
            .toInstant()
            .toEpochMilli()
}
