package com.gappulse.app

import android.content.Context
import com.gappulse.app.data.ai.GroqEnricher
import com.gappulse.app.data.export.Exporter
import com.gappulse.app.data.local.GapPulseDatabase
import com.gappulse.app.data.local.SourceHealthStore
import com.gappulse.app.data.local.UserPrefs
import com.gappulse.app.data.remote.HttpClient
import com.gappulse.app.data.remote.NetworkMonitor
import com.gappulse.app.data.remote.SourceRegistry
import com.gappulse.app.data.repository.LedgerRepository
import com.gappulse.app.data.repository.SignalRepository
import com.gappulse.app.data.repository.VaultRepository
import com.gappulse.app.domain.scoring.ScoringEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency injection: one place that builds the object graph. No DI framework needed. */
class AppContainer(context: Context) {
    val prefs = UserPrefs(context)
    val network = NetworkMonitor(context)
    private val db = GapPulseDatabase.build(context)
    private val http = HttpClient(userAgent = "GapPulse/${BuildConfig.VERSION_NAME} (FOSS Android app)")
    private val health = SourceHealthStore(context)

    /** Outlives screens: syncs started from the UI aren't cancelled by navigation. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val signalRepository = SignalRepository(
        dao = db.signalDao(),
        sources = SourceRegistry.default(
            http = http,
            patentsKey = { prefs.patentsApiKey.value },
            openAlexKey = { prefs.openAlexApiKey.value },
        ),
        engine = ScoringEngine(),
        prefs = prefs,
        health = health,
        enricher = GroqEnricher(http, prefs),
    )
    val vaultRepository = VaultRepository(db.gapDao())
    val ledgerRepository = LedgerRepository(db.predictionDao())
    val exporter = Exporter(vaultRepository, ledgerRepository)
}
