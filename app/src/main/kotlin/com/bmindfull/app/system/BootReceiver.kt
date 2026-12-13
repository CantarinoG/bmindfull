package com.bmindfull.app.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bmindfull.app.BMindfullApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Restores monitoring after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val container = (context.applicationContext as BMindfullApp).container
                if (container.settings.settings.first().monitoringEnabled) {
                    MonitorService.start(context.applicationContext)
                    WatchdogWorker.schedule(context.applicationContext)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
