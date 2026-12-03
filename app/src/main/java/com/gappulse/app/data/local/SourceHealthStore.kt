package com.gappulse.app.data.local

import android.content.Context
import com.gappulse.app.domain.model.SourceHealth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.min

/**
 * Remembers, per source: last success, last attempt, pause-until and consecutive failures.
 * This is what makes cooldowns, throttle pauses and the Settings health list survive restarts.
 */
class SourceHealthStore(context: Context) {

    private val prefs = context.getSharedPreferences("gappulse_source_health", Context.MODE_PRIVATE)
    private val _version = MutableStateFlow(0)
    /** Bumps on every change so the UI can re-read [snapshot]. */
    val version: StateFlow<Int> = _version.asStateFlow()

    fun get(name: String, enabled: Boolean = true) = SourceHealth(
        name = name,
        enabled = enabled,
        lastSuccessAt = prefs.getLong(k(name, "ok"), 0L),
        lastAttemptAt = prefs.getLong(k(name, "try"), 0L),
        pausedUntil = prefs.getLong(k(name, "pause"), 0L),
        consecutiveFailures = prefs.getInt(k(name, "fails"), 0),
        lastError = prefs.getString(k(name, "err"), null),
    )

    fun isPaused(name: String, now: Long = System.currentTimeMillis()) = get(name).pausedUntil > now

    fun inCooldown(name: String, cooldownMs: Long, now: Long = System.currentTimeMillis()) =
        now - get(name).lastAttemptAt < cooldownMs

    @Synchronized
    fun recordAttempt(name: String, now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(k(name, "try"), now).apply()
        bump()
    }

    @Synchronized
    fun recordSuccess(name: String, now: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(k(name, "ok"), now)
            .putInt(k(name, "fails"), 0)
            .putLong(k(name, "pause"), 0L)
            .remove(k(name, "err"))
            .apply()
        bump()
    }

    /**
     * Records a failure and decides how long to pause:
     *  - rate limited: max(Retry-After, 30 min x 2^(n-1)), capped at 12 h
     *  - restricted (401/403): 6 h, the key is missing/invalid or the endpoint blocks us
     *  - network/5xx: no pause until 3 failures in a row, then 1 h x 2^(n-3), capped at 12 h
     */
    @Synchronized
    fun recordFailure(
        name: String,
        error: String,
        rateLimited: Boolean,
        restricted: Boolean,
        retryAfterMs: Long?,
        now: Long = System.currentTimeMillis(),
    ): Long {
        val fails = prefs.getInt(k(name, "fails"), 0) + 1
        val pauseMs = when {
            rateLimited -> maxOf(retryAfterMs ?: 0L, capped(THIRTY_MIN shl min(fails - 1, 5)))
            restricted -> SIX_HOURS
            fails >= 3 -> capped(ONE_HOUR shl min(fails - 3, 4))
            else -> 0L
        }
        prefs.edit()
            .putInt(k(name, "fails"), fails)
            .putString(k(name, "err"), error.take(120))
            .putLong(k(name, "pause"), if (pauseMs > 0) now + pauseMs else 0L)
            .apply()
        bump()
        return pauseMs
    }

    fun resetPause(name: String) {
        prefs.edit().putLong(k(name, "pause"), 0L).putInt(k(name, "fails"), 0).apply()
        bump()
    }

    private fun capped(ms: Long) = min(ms, TWELVE_HOURS)
    private fun bump() { _version.value = _version.value + 1 }
    private fun k(name: String, field: String) = "${name.lowercase().replace(' ', '_')}.$field"

    private companion object {
        const val THIRTY_MIN = 30 * 60_000L
        const val ONE_HOUR = 60 * 60_000L
        const val SIX_HOURS = 6 * ONE_HOUR
        const val TWELVE_HOURS = 12 * ONE_HOUR
    }
}
