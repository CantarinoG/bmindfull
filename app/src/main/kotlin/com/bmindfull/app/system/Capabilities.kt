package com.bmindfull.app.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.bmindfull.core.trigger.Capability

/** Platform permissions that individual triggers depend on. */
object Capabilities {
    fun isGranted(context: Context, capability: Capability): Boolean = when (capability) {
        Capability.Location -> has(context, Manifest.permission.ACCESS_FINE_LOCATION)
        Capability.BackgroundLocation -> Build.VERSION.SDK_INT < 29 || has(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        Capability.NotificationAccess -> context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
        Capability.UsageAccess -> ForegroundAppDetector(context).hasAccess()
    }

    fun label(capability: Capability) = when (capability) {
        Capability.Location -> "Location permission"
        Capability.BackgroundLocation -> "Location \"Allow all the time\""
        Capability.NotificationAccess -> "Notification access"
        Capability.UsageAccess -> "Usage access"
    }

    /** Settings screen for capabilities that are not runtime permissions. */
    fun settingsIntent(capability: Capability): Intent? = when (capability) {
        Capability.NotificationAccess -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        Capability.UsageAccess -> ForegroundAppDetector.settingsIntent()
        else -> null
    }

    private fun has(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
