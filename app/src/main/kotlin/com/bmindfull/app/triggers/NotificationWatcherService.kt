package com.bmindfull.app.triggers

import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.bmindfull.core.triggers.NotificationEvent
import kotlinx.coroutines.flow.MutableSharedFlow

/** Where notification events from [NotificationWatcherService] are published. */
object NotificationBus {
    val events = MutableSharedFlow<NotificationEvent>(extraBufferCapacity = 32)
}

/** Needs "Notification access" to be granted in system settings. Reports new notifications only. */
class NotificationWatcherService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        // Skip our own, ongoing (e.g. media, downloads) and group-summary notifications.
        if (sbn.packageName == packageName || sbn.isOngoing) return
        if (notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY != 0) return
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)
        NotificationBus.events.tryEmit(NotificationEvent(sbn.packageName, label))
    }
}
