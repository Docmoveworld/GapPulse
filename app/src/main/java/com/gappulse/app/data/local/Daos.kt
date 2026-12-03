package com.gappulse.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SignalDao {

    /**
     * The feed. Rows stay visible for the whole session after you act on them
     * (actedAt >= sessionStart), so the pager never shifts under your thumb.
     * Rows fetched after [cutoff] wait behind the "new signals" banner.
     */
    @Query(
        """
        SELECT * FROM signals
        WHERE (status = 'NEW' OR actedAt >= :sessionStart)
          AND fetchedAt <= :cutoff
          AND category IN (:categories)
          AND gapScore >= :minGap
        ORDER BY score DESC, publishedAt DESC
        LIMIT :limit
        """
    )
    fun observeFeed(
        categories: List<String>,
        minGap: Int,
        sessionStart: Long,
        cutoff: Long,
        limit: Int,
    ): Flow<List<SignalEntity>>

    @Query("SELECT COUNT(*) FROM signals WHERE status = 'NEW' AND fetchedAt > :cutoff")
    fun observeNewSince(cutoff: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM signals")
    suspend fun count(): Int

    @Query("SELECT id, title, simhash FROM signals ORDER BY fetchedAt DESC LIMIT :limit")
    suspend fun recentFingerprints(limit: Int): List<Fingerprint>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<SignalEntity>): List<Long>

    /** Refresh live metrics for an already-known item without touching user state. */
    @Query(
        """
        UPDATE signals
        SET engagement = :engagement,
            velocity = :velocity,
            score = (:velocity * 45 + novelty * 30 + gapScore * 25) / 100
        WHERE id = :id
        """
    )
    suspend fun updateMetrics(id: String, engagement: Int, velocity: Int)

    /** Best unseen cards that the AI hasn't rewritten yet. */
    @Query("SELECT * FROM signals WHERE aiEnriched = 0 AND status = 'NEW' ORDER BY score DESC LIMIT :limit")
    suspend fun pendingAi(limit: Int): List<SignalEntity>

    @Query("SELECT * FROM signals WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): SignalEntity?

    @Query(
        """
        UPDATE signals
        SET summary = :summary, gapClue = :gap, hypothesis = :angle, twist = :twist, aiEnriched = 1
        WHERE id = :id
        """
    )
    suspend fun applyAi(id: String, summary: String, gap: String, angle: String, twist: String)

    @Query("UPDATE signals SET status = :status, actedAt = :at WHERE id = :id")
    suspend fun setStatus(id: String, status: String, at: Long)

    @Query("DELETE FROM signals WHERE status = 'SKIPPED' AND actedAt < :before")
    suspend fun pruneSkipped(before: Long)

    @Query("DELETE FROM signals WHERE status = 'NEW' AND fetchedAt < :before")
    suspend fun pruneStale(before: Long)
}

@Dao
interface GapDao {
    @Query("SELECT * FROM gaps ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GapEntity>>

    @Query("SELECT * FROM gaps ORDER BY createdAt DESC")
    suspend fun getAll(): List<GapEntity>

    /** Returns -1 when the gap (same signalId) is already saved. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(gap: GapEntity): Long

    @Query("SELECT * FROM gaps WHERE signalId = :signalId LIMIT 1")
    suspend fun bySignal(signalId: String): GapEntity?

    @Query("UPDATE gaps SET note = :note WHERE id = :id")
    suspend fun updateNote(id: Long, note: String)

    @Query("UPDATE gaps SET tags = :tags WHERE id = :id")
    suspend fun updateTags(id: Long, tags: String)

    @Query("DELETE FROM gaps WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface PredictionDao {
    @Query(
        """
        SELECT * FROM predictions
        ORDER BY CASE WHEN outcome = 'OPEN' THEN 0 ELSE 1 END, dueAt ASC, createdAt DESC
        """
    )
    fun observeAll(): Flow<List<PredictionEntity>>

    @Query("SELECT * FROM predictions ORDER BY createdAt DESC")
    suspend fun getAll(): List<PredictionEntity>

    @Insert
    suspend fun insert(prediction: PredictionEntity): Long

    @Query("SELECT * FROM predictions WHERE id = :id")
    suspend fun get(id: Long): PredictionEntity?

    @Query("UPDATE predictions SET outcome = :outcome, resolvedAt = :at WHERE id = :id")
    suspend fun resolve(id: Long, outcome: String, at: Long)

    @Query("UPDATE predictions SET dueAt = :dueAt, extendCount = extendCount + 1 WHERE id = :id")
    suspend fun extend(id: Long, dueAt: Long)
}
