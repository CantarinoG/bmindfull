package com.bmindfull.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bmindfull.app.BMindfullApp
import com.bmindfull.app.data.AppSettings
import com.bmindfull.app.system.MonitorController
import com.bmindfull.app.ui.theme.NavRow
import com.bmindfull.app.ui.theme.Palette
import com.bmindfull.app.ui.theme.Panel
import com.bmindfull.app.ui.theme.Pill
import com.bmindfull.app.ui.theme.StatusDot
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(onOpenSetup: () -> Unit, onOpenRules: () -> Unit, onOpenGemini: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as BMindfullApp).container
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val rules by container.rules.observeAll().collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()

    val steps = buildSteps(context, settings, {}, {}, {})
    val remaining = steps.count { !it.done }
    val activeRules = rules?.count { it.enabled } ?: 0

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Panel(Modifier.fillMaxWidth(), accent = if (settings.monitoringEnabled) Palette.Success else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusDot(if (settings.monitoringEnabled) Palette.Success else Palette.TextSecondary)
                        Text(if (settings.monitoringEnabled) "Watching" else "Paused", style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        when {
                            !settings.monitoringEnabled -> "Nothing will block you until you turn this on."
                            activeRules == 0 -> "No active rules yet. Create one to get started."
                            activeRules == 1 -> "1 rule is active."
                            else -> "$activeRules rules are active."
                        },
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.monitoringEnabled,
                    onCheckedChange = { scope.launch { MonitorController.setEnabled(context, it) } },
                )
            }
        }

        Panel(Modifier.fillMaxWidth(), accent = if (settings.testMode) Palette.Accent else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Test mode", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (settings.testMode) "On: blocks can be closed without reflecting, and are logged in History."
                        else "Off. Turn on to check that your rules fire when they should.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.testMode, onCheckedChange = { scope.launch { container.settings.setTestMode(it) } })
            }
        }

        if (remaining > 0) {
            Panel(Modifier.fillMaxWidth(), onClick = onOpenSetup, accent = Palette.Warning) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Finish setting up", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "$remaining of ${steps.size} steps left. Without them blocks may not show or may be skipped.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Pill("$remaining", Palette.Warning)
                }
            }
        }

        if (!settings.hasApiKey) {
            NavRow("Add your Gemini key", "Reflections are not judged without it.", onOpenGemini)
        }
        if (rules?.isEmpty() == true) {
            NavRow("Create your first rule", "Choose when the block should appear.", onOpenRules)
        }

        OutlinedButton(
            onClick = { scope.launch { container.coordinator.fireTest() } },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Preview the block screen") }
    }
}
