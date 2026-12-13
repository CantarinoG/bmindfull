package com.bmindfull.app.system

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bmindfull.app.BMindfullApp
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Restarts the monitor if the OS (or MIUI) killed it. 15 minutes is WorkManager's minimum.
 * Starting a foreground service from the background relies on the app being exempt from
 * battery optimization, which onboarding asks for.
 */
class WatchdogWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as BMindfullApp).container
        if (container.settings.settings.first().monitoringEnabled && !MonitorService.running) {
            runCatching { MonitorService.start(applicationContext) }
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "monitor-watchdog"

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                NAME, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WatchdogWorker>(15, TimeUnit.MINUTES).build(),
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
