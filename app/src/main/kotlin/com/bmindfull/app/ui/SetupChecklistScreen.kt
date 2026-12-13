package com.bmindfull.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import com.bmindfull.app.ui.theme.Palette
import com.bmindfull.app.ui.theme.Pill
import com.bmindfull.app.ui.theme.Panel
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bmindfull.app.BMindfullApp
import com.bmindfull.app.data.AppSettings
import com.bmindfull.app.system.ForegroundAppDetector
import com.bmindfull.app.system.MonitorController
import com.bmindfull.app.system.SystemSettings
import kotlinx.coroutines.launch

internal data class SetupStep(
    val id: String,
    val title: String,
    val description: String,
    val done: Boolean,
    /** Manual steps cannot be detected; the user confirms them. */
    val manual: Boolean,
    val actionLabel: String?,
    val action: (() -> Unit)?,
)

@Composable
fun SetupChecklistScreen() {
    val context = LocalContext.current
    val container = (context.applicationContext as BMindfullApp).container
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val scope = rememberCoroutineScope()

    // Permissions are granted outside the app, so re-read them every time we come back.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    @Suppress("UNUSED_EXPRESSION") refresh
    val steps = buildSteps(context, settings, {}, requestMicrophone = {
        micLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
    }, requestNotifications = {
        if (Build.VERSION.SDK_INT >= 33) notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }, openGemini = null)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val done = steps.count { it.done }
        Text(
            "$done of ${steps.size} done. Everything here makes blocks harder to get around, or lets triggers work in the background.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinearProgressIndicator(progress = { done / steps.size.toFloat() }, Modifier.fillMaxWidth(), trackColor = MaterialTheme.colorScheme.outline)
        steps.forEach { step -> StepCard(step) { d -> scope.launch { container.settings.setStepAcknowledged(step.id, d) } } }
        Spacer(Modifier.padding(8.dp))
    }
}

internal fun buildSteps(context: Context, settings: AppSettings, onOpenGemini: () -> Unit, requestMicrophone: () -> Unit, requestNotifications: () -> Unit, openGemini: (() -> Unit)? = onOpenGemini): List<SetupStep> {
    fun open(intent: Intent) = { context.startActivity(intent) }
    val steps = mutableListOf(
        SetupStep(
            "gemini", "Gemini API key",
            "Needed to judge your reflections. Without it, reflections are saved unverified and never block you.",
            settings.hasApiKey, false, openGemini?.let { "Set up" }, openGemini,
        ),
        SetupStep(
            "notifications", "Notifications",
            "Lets the always-on service show its status notification.",
            SystemSettings.hasNotificationPermission(context), false, "Allow", requestNotifications,
        ),
        SetupStep(
            "overlay", "Display over other apps",
            "Required to show the block screen on top of everything.",
            SystemSettings.canDrawOverlays(context), false, "Open settings", open(SystemSettings.overlayIntent(context)),
        ),
        SetupStep(
            "microphone", "Microphone (optional)",
            "Lets you answer a block by recording your voice instead of typing. The clip is sent to Gemini, " +
                "transcribed, and deleted from the phone once it has been judged.",
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            false, "Allow", requestMicrophone,
        ),
        SetupStep(
            "usage", "Usage access",
            "Lets the block notice which app is open, so essential apps work without opening a loophole.",
            ForegroundAppDetector(context).hasAccess(), false, "Open settings",
            open(ForegroundAppDetector.settingsIntent()),
        ),
        SetupStep(
            "guard", "Block guard (accessibility)",
            "Closes the notification shade while a block is showing, so it cannot be used to get around it. " +
                "Turn on \"bmindfull\" under Downloaded apps. If it is greyed out, open the app's info page, " +
                "tap the ⋮ menu and choose \"Allow restricted settings\" first.",
            SystemSettings.isBlockGuardEnabled(context), false, "Open settings",
            open(SystemSettings.accessibilityIntent()),
        ),
        SetupStep(
            "battery", "Unrestricted battery",
            "Stops Android from killing the monitor in the background.",
            SystemSettings.isIgnoringBatteryOptimizations(context), false, "Allow",
            open(SystemSettings.batteryOptimizationIntent(context)),
        ),
    )
    if (SystemSettings.isXiaomi) {
        steps += listOf(
            SetupStep(
                "xiaomi_autostart", "Xiaomi: Autostart",
                "Turn on Autostart for bmindfull so it can restart after a reboot.",
                "xiaomi_autostart" in settings.acknowledgedSteps, true, "Open Autostart",
                open(SystemSettings.autostartIntent(context)),
            ),
            SetupStep(
                "xiaomi_popup", "Xiaomi: background pop-ups",
                "Under Other permissions, allow \"Display pop-up windows while running in the background\" " +
                    "and \"Show on Lock screen\". Also set Battery saver to \"No restrictions\".",
                "xiaomi_popup" in settings.acknowledgedSteps, true, "Open permissions",
                open(SystemSettings.miuiPermissionEditorIntent(context)),
            ),
            SetupStep(
                "xiaomi_recents", "Xiaomi: lock in recents",
                "Open the recents screen and pin the bmindfull card (long-press, then the lock icon) " +
                    "so clearing memory does not kill it.",
                "xiaomi_recents" in settings.acknowledgedSteps, true, null, null,
            ),
        )
    }
    return steps
}

@Composable
private fun StepCard(step: SetupStep, onAcknowledge: (Boolean) -> Unit) {
    Panel(Modifier.fillMaxWidth(), accent = if (step.done) Palette.Success else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(step.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (step.done) Pill("Done", Palette.Success) else Pill("To do", Palette.Warning)
        }
        Text(step.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step.action != null && step.actionLabel != null) {
                if (step.done) OutlinedButton(onClick = step.action) { Text(step.actionLabel) }
                else Button(onClick = step.action) { Text(step.actionLabel) }
            }
            if (step.manual) {
                OutlinedButton(onClick = { onAcknowledge(!step.done) }) {
                    Text(if (step.done) "Mark as not done" else "I did this")
                }
            }
        }
    }
}
