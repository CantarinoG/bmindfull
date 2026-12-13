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
import androidx.compose.material3.Card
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

private data class SetupStep(
    val id: String,
    val title: String,
    val description: String,
    val done: Boolean,
    /** Manual steps cannot be detected; the user confirms them. */
    val manual: Boolean,
    val actionLabel: String?,
    val action: (() -> Unit)?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(onOpenAllowedApps: () -> Unit, onOpenGemini: () -> Unit, onOpenHistory: () -> Unit, onOpenRules: () -> Unit) {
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
    val steps = buildSteps(context, settings, onOpenGemini, requestMicrophone = {
        micLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
    }, requestNotifications = {
        if (Build.VERSION.SDK_INT >= 33) notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    })

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("bmindfull", style = MaterialTheme.typography.headlineMedium)

        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Monitoring", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (settings.monitoringEnabled) "Running in the background" else "Off",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Switch(
                    checked = settings.monitoringEnabled,
                    onCheckedChange = { scope.launch { MonitorController.setEnabled(context, it) } },
                )
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenRules) { Text("Rules") }
            OutlinedButton(onClick = onOpenAllowedApps) { Text("Essential apps (${settings.allowedApps.size})") }
            OutlinedButton(onClick = onOpenGemini) { Text("Gemini") }
            OutlinedButton(onClick = onOpenHistory) { Text("History") }
            OutlinedButton(onClick = { scope.launch { container.coordinator.fireTest() } }) { Text("Test block screen") }
        }

        Text("Setup", style = MaterialTheme.typography.titleMedium)
        steps.forEach { step -> StepCard(step) { done -> scope.launch { container.settings.setStepAcknowledged(step.id, done) } } }
        Spacer(Modifier.padding(8.dp))
    }
}

private fun buildSteps(context: Context, settings: AppSettings, onOpenGemini: () -> Unit, requestMicrophone: () -> Unit, requestNotifications: () -> Unit): List<SetupStep> {
    fun open(intent: Intent) = { context.startActivity(intent) }
    val steps = mutableListOf(
        SetupStep(
            "gemini", "Gemini API key",
            "Needed to judge your reflections. Without it, reflections are saved unverified and never block you.",
            settings.hasApiKey, false, "Set up", onOpenGemini,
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
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(step.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(if (step.done) "✓ Done" else "To do", style = MaterialTheme.typography.labelLarge)
            }
            Text(step.description, style = MaterialTheme.typography.bodyMedium)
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
}
