package com.bmindfull.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bmindfull.app.BMindfullApp
import com.bmindfull.app.data.AppSettings
import com.bmindfull.app.ui.theme.NavRow

@Composable
fun SettingsScreen(onOpenGemini: () -> Unit, onOpenApps: () -> Unit, onOpenSetup: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as BMindfullApp).container
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val steps = buildSteps(context, settings, {}, {}, {})

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NavRow("Gemini", if (settings.hasApiKey) "Key saved · ${settings.geminiModel}" else "No key yet", onOpenGemini)
        NavRow(
            "Essential apps",
            if (settings.allowedApps.isEmpty()) "None. Apps you can still open during a block."
            else "${settings.allowedApps.size} reachable during a block",
            onOpenApps,
        )
        NavRow("Setup checklist", "${steps.count { it.done }} of ${steps.size} done", onOpenSetup)
    }
}
