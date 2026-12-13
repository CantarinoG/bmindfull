package com.bmindfull.app.triggers

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.PowerManager
import com.bmindfull.core.triggers.ForegroundApp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

/** Whether the screen is on; there is no point watching the foreground app otherwise. */
internal fun screenOn(context: Context): Flow<Boolean> = callbackFlow {
    val power = context.getSystemService(PowerManager::class.java)
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) { trySend(power.isInteractive) }
    }
    context.registerReceiver(receiver, IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_SCREEN_OFF)
    })
    trySend(power.isInteractive)
    awaitClose { context.unregisterReceiver(receiver) }
}.distinctUntilChanged()

/** Follows the foreground app through Usage Access events, keeping state between polls. */
internal class ForegroundTracker(context: Context) {
    private val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private var foreground: String? = null
    private var lastPoll = System.currentTimeMillis() - 5 * 60_000

    fun poll(): String? {
        val now = System.currentTimeMillis()
        val events = manager.queryEvents(lastPoll - 1_000, now)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> foreground = event.packageName
                UsageEvents.Event.ACTIVITY_PAUSED -> if (foreground == event.packageName) foreground = null
            }
        }
        lastPoll = now
        return foreground
    }
}

object AppUsageSource {
    private const val POLL_MS = 2_000L
    private const val LOOKBACK_DAYS = 30L

    @OptIn(ExperimentalCoroutinesApi::class)
    fun foreground(context: Context): Flow<ForegroundApp?> {
        val app = context.applicationContext
        val pm = app.packageManager
        val ignoredPackages = ignoredPackages(app)
        val usage = UsageCache(app)

        return screenOn(app).flatMapLatest { on ->
            if (!on) flowOf<ForegroundApp?>(null)
            else flow {
                val tracker = ForegroundTracker(app)
                while (true) {
                    val pkg = tracker.poll()
                    emit(
                        if (pkg == null || pkg in ignoredPackages) null
                        else runCatching {
                            ForegroundApp(
                                packageName = pkg,
                                label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(),
                                installedAtMillis = pm.getPackageInfo(pkg, 0).firstInstallTime,
                                recentUsageMinutes = usage.minutes(pkg),
                            )
                        }.getOrNull(),
                    )
                    delay(POLL_MS)
                }
            }
        }.distinctUntilChanged()
    }

    /** Launchers, system UI and this app: never "an app you are using". */
    private fun ignoredPackages(context: Context): Set<String> {
        val home = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY,
        ).map { it.activityInfo.packageName }
        return (home + listOf(context.packageName, "com.android.systemui", "android")).toSet()
    }

    /** Minutes in the foreground per package over the lookback period, refreshed every few minutes. */
    private class UsageCache(private val context: Context) {
        private var loadedAt = 0L
        private var minutes: Map<String, Long> = emptyMap()

        fun minutes(pkg: String): Long {
            val now = System.currentTimeMillis()
            if (now - loadedAt > 10 * 60_000) {
                val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                minutes = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - LOOKBACK_DAYS * 86_400_000, now)
                    .groupBy { it.packageName }
                    .mapValues { (_, stats) -> stats.sumOf { it.totalTimeInForeground } / 60_000 }
                loadedAt = now
            }
            return minutes[pkg] ?: 0
        }
    }
}
