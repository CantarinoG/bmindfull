package com.bmindfull.app.ui.rules

import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.bmindfull.core.trigger.Capability

/** Changes whenever the user may have granted something, so status text recomputes. */
val LocalCapabilityTick = compositionLocalOf { 0 }

/** Returns a function that asks for [Capability], via a permission dialog or the right settings page. */
@Composable
fun rememberCapabilityRequester(onChanged: () -> Unit): (Capability) -> Unit {
    val context: Context = LocalContext.current
    val foreground = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChanged() }
    val background = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    return { capability ->
        when (capability) {
            Capability.Location ->
                foreground.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            Capability.BackgroundLocation -> background.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            else -> com.bmindfull.app.system.Capabilities.settingsIntent(capability)?.let {
                context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
