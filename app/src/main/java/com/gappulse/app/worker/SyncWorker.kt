package com.gappulse.app.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gappulse.app.GapPulseApp
import com.gappulse.app.domain.model.SyncTrigger
import com.gappulse.app.util.AppLog
import java.util.concurrent.TimeUnit

/** Background ingestion. WorkManager retries with exponential backoff if every source failed. */
class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as GapPulseApp).container
        val outcome = container.signalRepository.sync(SyncTrigger.BACKGROUND)
        AppLog.i(
            "worker_sync", "attempt" to runAttemptCount, "new" to outcome.newCount,
            "allFailed" to outcome.allFailed, "paused" to outcome.paused.size,
        )
        return if (outcome.allFailed && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
    }

    private companion object {
        const val MAX_RETRIES = 3
    }
}

object SyncScheduler {
    private const val PERIODIC_NAME = "gappulse-periodic-sync"

    /**
     * Every 8 h with a 2 h flex window, so a run lands 6-8 h after the previous one,
     * only on a connected network and not on low battery.
     */
    fun schedulePeriodic(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<SyncWorker>(
            8, TimeUnit.HOURS,
            2, TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
