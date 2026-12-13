package com.bmindfull.app.overlay

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.bmindfull.app.system.BlockUi
import kotlinx.coroutines.launch

/** An app the user may open from inside the block. */
data class AllowedApp(val packageName: String, val label: String, val icon: Drawable?)

@Composable
fun BlockContent(
    ui: BlockUi,
    allowedApps: List<AllowedApp>,
    canDictate: Boolean,
    onSubmit: suspend (String) -> Unit,
    onOpenApp: (AllowedApp) -> Unit,
    onDictate: () -> Unit,
    onStopDictating: () -> Unit,
) {
    var text by rememberSaveable(ui.reflectionId) { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf("") }
    var dictationError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        DictationBus.events.collect { event ->
            when (event) {
                DictationBus.Event.Listening -> { listening = true; dictationError = null }
                is DictationBus.Event.Partial -> heard = event.text
                is DictationBus.Event.Final -> { text = appendDictation(text, event.text); listening = false; heard = "" }
                is DictationBus.Event.Failed -> { listening = false; heard = ""; dictationError = event.message }
            }
        }
    }
    val length = text.trim().length
    val longEnough = length >= ui.minLength

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Pause and reflect", style = MaterialTheme.typography.headlineMedium, color = Color.White)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(ui.ruleName, style = MaterialTheme.typography.labelLarge, color = Color(0xFF9AA7B4))
            ui.reasons.forEach {
                Text("• ${it.message}", style = MaterialTheme.typography.bodyLarge, color = Color.White)
            }
        }

        Text(ui.prompt, style = MaterialTheme.typography.titleMedium, color = Color(0xFFBFD7FF))

        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5,
            enabled = !submitting,
            label = { Text("Your reflection") },
        )

        if (canDictate) {
            OutlinedButton(
                onClick = if (listening) onStopDictating else { { dictationError = null; onDictate() } },
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (listening) "Stop dictating" else "Dictate with your voice") }
            if (listening) {
                Text(
                    if (heard.isBlank()) "Listening…" else "Heard: $heard",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFBFD7FF),
                )
            }
            dictationError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF9C9C)) }
        }

        Text(
            if (ui.minLength > 0) "$length / ${ui.minLength} characters minimum" else "$length characters",
            style = MaterialTheme.typography.bodySmall,
            color = if (longEnough) Color(0xFF8FD18F) else Color(0xFF9AA7B4),
        )

        ui.rejectionNote?.let {
            Text("Not accepted: $it", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFF9C9C))
        }

        Button(
            onClick = {
                submitting = true
                scope.launch {
                    try { onSubmit(text) } finally { submitting = false }
                }
            },
            enabled = longEnough && !submitting,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (submitting) "Checking…" else "Submit") }

        if (allowedApps.isNotEmpty()) {
            Text("Essential apps", style = MaterialTheme.typography.labelLarge, color = Color(0xFF9AA7B4))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                allowedApps.forEach { app ->
                    Column(
                        Modifier.clickable { onOpenApp(app) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        app.icon?.let {
                            Image(it.toBitmap(96, 96).asImageBitmap(), app.label, Modifier.size(48.dp))
                        }
                        Text(app.label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun ReturnPill(onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.padding(8.dp)) { Text("Back to reflection") }
}
