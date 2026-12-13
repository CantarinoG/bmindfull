package com.bmindfull.app.system

import android.content.Context
import com.bmindfull.app.BMindfullApp

/** Turns background monitoring on or off, keeping the setting, service and watchdog in step. */
object MonitorController {
    suspend fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext as BMindfullApp
        app.container.settings.setMonitoringEnabled(enabled)
        if (enabled) {
            MonitorService.start(app)
            WatchdogWorker.schedule(app)
        } else {
            WatchdogWorker.cancel(app)
            MonitorService.stop(app)
        }
    }
}
