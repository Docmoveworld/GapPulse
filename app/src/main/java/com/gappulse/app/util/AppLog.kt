package com.gappulse.app.util

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Structured key=value logging: `event=sync_source_done source=arxiv count=12`.
 * Easy to grep in logcat, easy to ship to a log backend later.
 */
object AppLog {
    private const val TAG = "GapPulse"

    fun i(event: String, vararg fields: Pair<String, Any?>) {
        Log.i(TAG, format(event, fields))
    }

    fun w(event: String, error: Throwable?, vararg fields: Pair<String, Any?>) {
        Log.w(TAG, format(event, fields), error)
    }

    fun e(event: String, error: Throwable?, vararg fields: Pair<String, Any?>) {
        Log.e(TAG, format(event, fields), error)
    }

    private fun format(event: String, fields: Array<out Pair<String, Any?>>): String = buildString {
        append("event=").append(event)
        for ((k, v) in fields) append(' ').append(k).append('=').append(v)
    }

    /** Writes uncaught crashes to files/crash.log (last one kept), then lets Android handle the crash. */
    fun installCrashHandler(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val file = File(context.filesDir, "crash.log")
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                file.writeText("time=${Instant.now()} thread=${thread.name}\n$sw")
            }
            Log.e(TAG, "event=crash thread=${thread.name}", throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }
}
