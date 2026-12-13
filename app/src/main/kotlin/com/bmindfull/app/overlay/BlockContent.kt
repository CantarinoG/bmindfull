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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Brush
import com.bmindfull.app.ui.theme.BMindfullTheme
import com.bmindfull.app.ui.theme.Palette
import com.bmindfull.app.ui.theme.Panel
import com.bmindfull.app.ui.theme.Pill
import com.bmindfull.app.ui.theme.SectionTitle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.bmindfull.app.system.UserReflection
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** An app the user may open from inside the block. */
data class AllowedApp(val packageName: String, val label: String, val icon: Drawable?)

@Composable
fun BlockContent(
    ui: BlockUi,
    allowedApps: List<AllowedApp>,
    canRecord: Boolean,
    onSubmit: suspend (UserReflection) -> Unit,
    onOpenApp: (AllowedApp) -> Unit,
    onRecord: () -> Unit,
    onStopRecording: () -> Unit,
    onDiscardVoice: (String) -> Unit,
    onExitPreview: () -> Unit = {},
) {
    var text by rememberSaveable(ui.reflectionId) { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var recordError by remember { mutableStateOf<String?>(null) }
    // A recorded clip belongs to one attempt: it is gone once the attempt has been judged.
    var voice by remember(ui.reflectionId, ui.version) { mutableStateOf<RecordingBus.Event.Finished?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        RecordingBus.events.collect { event ->
            when (event) {
                is RecordingBus.Event.Started -> { recording = true; recordError = null; elapsed = 0 }
                is RecordingBus.Event.Finished -> { recording = false; voice = event }
                is RecordingBus.Event.Failed -> { recording = false; recordError = event.message }
            }
        }
    }
    LaunchedEffect(recording) {
        val started = System.currentTimeMillis()
        while (recording) {
            elapsed = System.currentTimeMillis() - started
            delay(250)
        }
    }
    val length = text.trim().length
    val longEnough = length >= ui.minLength
    val canSubmit = (voice != null || longEnough) && !submitting && !recording

    BMindfullTheme {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0E1220), Palette.Background)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (ui.preview) Panel(Modifier.fillMaxWidth(), accent = Palette.Accent) {
            Text(if (ui.testMode) "Test mode" else "Preview", style = MaterialTheme.typography.labelMedium, color = Palette.Accent)
            Text(
                if (ui.testMode) "This rule fired, as it should. Close this to carry on; it will be logged in History."
                else "Nothing is blocked. You can leave at any time.",
                style = MaterialTheme.typography.bodyMedium, color = Palette.TextPrimary,
            )
            Button(onClick = onExitPreview, modifier = Modifier.fillMaxWidth()) { Text(if (ui.testMode) "Close (test mode)" else "Exit preview") }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("PAUSE", style = MaterialTheme.typography.labelMedium, color = Palette.Accent)
            Text("Take a moment to reflect", style = MaterialTheme.typography.headlineMedium, color = Palette.TextPrimary)
        }

        Panel(Modifier.fillMaxWidth(), accent = Palette.Warning) {
            Text(ui.ruleName, style = MaterialTheme.typography.labelMedium, color = Palette.TextSecondary)
            ui.reasons.forEach {
                Text(it.message, style = MaterialTheme.typography.bodyLarge, color = Palette.TextPrimary)
            }
        }

        Text(ui.prompt, style = MaterialTheme.typography.titleLarge, color = Palette.TextPrimary)

        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5,
            shape = MaterialTheme.shapes.large,
            enabled = !submitting && voice == null && !recording,
            placeholder = { Text("Write your reflection…") },
        )

        val clip = voice
        when {
            clip != null -> Pill(
                "Voice recorded · ${formatDuration(clip.durationMillis)}" +
                    if (ui.minLength > 0) " · at least ${ui.minLength} characters must be said" else "",
                Palette.Success,
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ui.minLength > 0) LinearProgressIndicator(
                    progress = { (length / ui.minLength.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (longEnough) Palette.Success else Palette.Accent,
                    trackColor = Palette.Outline,
                )
                Text(
                    if (ui.minLength > 0) "$length / ${ui.minLength} characters" else "$length characters",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (longEnough) Palette.Success else Palette.TextSecondary,
                )
            }
        }

        if (canRecord) {
            if (clip != null) {
                OutlinedButton(
                    onClick = { onDiscardVoice(clip.path); voice = null },
                    enabled = !submitting,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Discard recording") }
            } else {
                OutlinedButton(
                    onClick = if (recording) onStopRecording else { { recordError = null; onRecord() } },
                    enabled = !submitting,
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (recording) ButtonDefaults.outlinedButtonColors(contentColor = Palette.Danger) else ButtonDefaults.outlinedButtonColors(),
                ) { Text(if (recording) "● Stop recording (${formatDuration(elapsed)})" else "Or record it by voice") }
            }
            recordError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Danger) }
        }

        ui.rejectionNote?.let {
            Panel(Modifier.fillMaxWidth(), accent = Palette.Danger) {
                Text("Not accepted", style = MaterialTheme.typography.labelMedium, color = Palette.Danger)
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.TextPrimary)
            }
        }

        Button(
            onClick = {
                submitting = true
                val input = clip?.let { UserReflection.Voice(it.path) } ?: UserReflection.Text(text)
                scope.launch {
                    try { onSubmit(input) } finally { submitting = false }
                }
            },
            enabled = canSubmit,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(if (submitting) "Checking…" else "Submit", style = MaterialTheme.typography.titleMedium) }

        if (allowedApps.isNotEmpty()) {
            SectionTitle("Essential apps")
            Panel(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    allowedApps.forEach { app ->
                        Column(
                            Modifier.clickable { onOpenApp(app) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            app.icon?.let {
                                Image(it.toBitmap(96, 96).asImageBitmap(), app.label, Modifier.size(48.dp))
                            }
                            Text(app.label, style = MaterialTheme.typography.labelSmall, color = Palette.TextPrimary, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
fun ReturnPill(onClick: () -> Unit) {
    BMindfullTheme { Button(onClick = onClick, modifier = Modifier.padding(8.dp)) { Text("Back to reflection") } }
}
