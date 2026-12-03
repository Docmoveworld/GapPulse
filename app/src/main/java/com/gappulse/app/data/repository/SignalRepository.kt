package com.gappulse.app.data.repository

import com.gappulse.app.data.fixtures.SampleSignals
import com.gappulse.app.data.local.SignalDao
import com.gappulse.app.data.local.SignalEntity
import com.gappulse.app.data.local.SourceHealthStore
import com.gappulse.app.data.local.UserPrefs
import com.gappulse.app.data.local.toDomain
import com.gappulse.app.data.local.toEntity
import com.gappulse.app.data.remote.HttpException
import com.gappulse.app.data.remote.SignalSource
import com.gappulse.app.domain.model.FeedFilter
import com.gappulse.app.domain.model.RawSignal
import com.gappulse.app.domain.model.Signal
import com.gappulse.app.domain.model.SignalStatus
import com.gappulse.app.domain.model.SourceHealth
import com.gappulse.app.domain.model.SyncOutcome
import com.gappulse.app.domain.model.SyncStatus
import com.gappulse.app.domain.model.SyncTrigger
import com.gappulse.app.domain.scoring.ScoringEngine
import com.gappulse.app.domain.scoring.SimHash
import com.gappulse.app.domain.scoring.TextUtils
import com.gappulse.app.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex

/**
 * Owns ingestion. Room is the single source of truth: the network only ever writes into it.
 *
 * Refresh policy:
 *  - BACKGROUND (WorkManager, every 6-8 h): every enabled, non-paused source
 *  - LAUNCH: only if the last successful sync is older than 4 h
 *  - MANUAL (refresh button): skips any source attempted in the last 30 min
 *  - Throttled / blocked / repeatedly failing sources pause themselves (see SourceHealthStore)
 */
class SignalRepository(
    private val dao: SignalDao,
    private val sources: List<SignalSource>,
    private val engine: ScoringEngine,
    private val prefs: UserPrefs,
    private val health: SourceHealthStore,
) {
    private val syncLock = Mutex()
    private val _syncStatus = MutableStateFlow<SyncStatus>(SyncStatus.Idle(prefs.lastSyncAt))
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _lastSuccessAt = MutableStateFlow(prefs.lastSyncAt)
    /** Time of the last sync where at least one source succeeded. Drives the cache badge. */
    val lastSuccessAt: StateFlow<Long> = _lastSuccessAt.asStateFlow()

    val healthVersion: StateFlow<Int> get() = health.version

    fun sourceHealth(): List<SourceHealth> = sources.map { health.get(it.name, it.isEnabled()) }

    fun resumeSource(name: String) = health.resetPause(name)

    fun observeFeed(filter: FeedFilter, sessionStart: Long, cutoff: Long, limit: Int): Flow<List<Signal>> =
        dao.observeFeed(
            categories = filter.categories.map { it.name },
            minGap = filter.minGap,
            sessionStart = sessionStart,
            cutoff = cutoff,
            limit = limit,
        ).map { rows -> rows.map { it.toDomain() } }

    fun observeNewSince(cutoff: Long): Flow<Int> = dao.observeNewSince(cutoff)

    suspend fun markStatus(id: String, status: SignalStatus) {
        dao.setStatus(id, status.name, System.currentTimeMillis())
    }

    /** First launch: seed curated fallback records so the feed works with zero network. */
    suspend fun ensureSeeded() {
        if (prefs.seeded) return
        if (dao.count() == 0) {
            val inserted = ingest(SampleSignals.all(System.currentTimeMillis()))
            AppLog.i("seed_done", "inserted" to inserted)
        }
        prefs.seeded = true
    }

    fun isStale(now: Long = System.currentTimeMillis()): Boolean = now - prefs.lastSyncAt > STALE_AFTER_MS

    /**
     * Fetch the eligible sources in parallel, tolerate partial failure, dedupe, score, store.
     * Safe to call concurrently: a second caller returns immediately (skipped = true).
     */
    suspend fun sync(trigger: SyncTrigger): SyncOutcome {
        if (!syncLock.tryLock()) return SyncOutcome(0, emptyList(), 0, skipped = true)
        return try {
            val now = System.currentTimeMillis()
            val enabled = sources.filter { it.isEnabled() }
            val paused = enabled.filter { health.isPaused(it.name, now) }
            val cooled = if (trigger == SyncTrigger.MANUAL) {
                enabled.filter { it !in paused && health.inCooldown(it.name, MANUAL_COOLDOWN_MS, now) }
            } else {
                emptyList()
            }
            val eligible = enabled - paused.toSet() - cooled.toSet()

            if (eligible.isEmpty()) {
                AppLog.i("sync_nothing_to_do", "trigger" to trigger, "paused" to paused.size, "cooled" to cooled.size)
                _syncStatus.value = SyncStatus.Idle(prefs.lastSyncAt)
                return SyncOutcome(0, emptyList(), 0, cooledDown = cooled.map { it.name }, paused = paused.map { it.name })
            }

            _syncStatus.value = SyncStatus.Running
            val results: List<Pair<String, List<RawSignal>?>> = coroutineScope {
                eligible.map { source -> async { fetchOne(source) } }.awaitAll()
            }
            val failed = results.filter { it.second == null }.map { it.first }
            val newCount = ingest(results.mapNotNull { it.second }.flatten())
            prune()

            val done = System.currentTimeMillis()
            val outcome = SyncOutcome(
                newCount = newCount,
                failedSources = failed,
                totalSources = eligible.size,
                cooledDown = cooled.map { it.name },
                paused = paused.map { it.name },
            )
            _syncStatus.value = if (outcome.allFailed) {
                SyncStatus.Failed(done, "All sources unreachable")
            } else {
                prefs.lastSyncAt = done
                _lastSuccessAt.value = done
                SyncStatus.Done(done, newCount, failed + paused.map { it.name })
            }
            AppLog.i(
                "sync_done", "trigger" to trigger, "new" to newCount, "failed" to failed.joinToString("|"),
                "paused" to paused.size, "cooled" to cooled.size, "contacted" to eligible.size,
            )
            outcome
        } catch (e: CancellationException) {
            _syncStatus.value = SyncStatus.Idle(prefs.lastSyncAt)
            throw e
        } catch (e: Exception) {
            AppLog.e("sync_crashed", e)
            _syncStatus.value = SyncStatus.Failed(System.currentTimeMillis(), e.message ?: "Sync failed")
            SyncOutcome(0, sources.map { it.name }, sources.size)
        } finally {
            syncLock.unlock()
        }
    }

    private suspend fun fetchOne(source: SignalSource): Pair<String, List<RawSignal>?> {
        val started = System.currentTimeMillis()
        health.recordAttempt(source.name, started)
        return try {
            val items = source.fetch()
            health.recordSuccess(source.name)
            AppLog.i("sync_source_done", "source" to source.name, "count" to items.size, "ms" to System.currentTimeMillis() - started)
            source.name to items
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val http = e as? HttpException
            val pauseMs = health.recordFailure(
                name = source.name,
                error = e.message ?: e.javaClass.simpleName,
                rateLimited = http?.rateLimited == true,
                restricted = http?.restricted == true,
                retryAfterMs = http?.retryAfterMs,
            )
            AppLog.w("sync_source_failed", e, "source" to source.name, "pausedForMs" to pauseMs)
            source.name to null
        }
    }

    /** Idempotent ingest: exact-key dedup (DB primary key) + near-duplicate SimHash dedup. */
    private suspend fun ingest(raws: List<RawSignal>): Int {
        if (raws.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val recent = dao.recentFingerprints(RECENT_WINDOW)
        val knownIds = recent.map { it.id }.toHashSet()
        val knownHashes = recent.map { it.simhash }.toMutableList()
        val recentTokens = recent.map { TextUtils.tokens(it.title).toSet() }.toMutableList()

        val fresh = ArrayList<SignalEntity>()
        for (raw in raws.distinctBy { ScoringEngine.dedupKey(it) }) {
            if (raw.title.isBlank()) continue
            val key = ScoringEngine.dedupKey(raw)
            if (key in knownIds) {
                // Same item seen again: refresh its momentum only.
                dao.updateMetrics(key, raw.engagement, engine.velocity(raw.engagement, raw.publishedAtMillis))
                continue
            }
            val scored = engine.score(raw, recentTokens)
            if (SimHash.isNearDuplicate(scored.simhash, raw.title, knownHashes)) continue
            fresh += scored.toEntity(now)
            knownIds += key
            knownHashes += scored.simhash
            recentTokens += TextUtils.tokens(raw.title).toSet()
        }
        if (fresh.isEmpty()) return 0
        return dao.insertAll(fresh).count { it != -1L }
    }

    private suspend fun prune() {
        val now = System.currentTimeMillis()
        dao.pruneSkipped(now - 3 * DAY_MS)
        dao.pruneStale(now - 21 * DAY_MS)
    }

    companion object {
        private const val RECENT_WINDOW = 600
        private const val DAY_MS = 86_400_000L
        const val STALE_AFTER_MS = 4 * 60 * 60 * 1000L
        const val MANUAL_COOLDOWN_MS = 30 * 60 * 1000L
    }
}
