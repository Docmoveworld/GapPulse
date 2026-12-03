package com.gappulse.app

import android.app.Application
import com.gappulse.app.util.AppLog
import com.gappulse.app.worker.SyncScheduler

class GapPulseApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AppLog.installCrashHandler(this)
        container = AppContainer(this)
        SyncScheduler.schedulePeriodic(this)
        AppLog.i("app_start", "version" to BuildConfig.VERSION_NAME)
    }
}
