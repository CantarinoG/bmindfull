package com.bmindfull.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bmindfull.app.BMindfullApp
import com.bmindfull.app.ui.theme.SectionTitle
import com.bmindfull.app.data.AppSettings
import com.bmindfull.core.ai.GeminiException
import com.bmindfull.core.ai.GeminiModel
import com.bmindfull.core.ai.pickModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun GeminiSettingsScreen() {
    val context = LocalContext.current
    val container = (context.applicationContext as BMindfullApp).container
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val scope = rememberCoroutineScope()

    var keyInput by remember { mutableStateOf("") }
    var promptInput by remember { mutableStateOf<String?>(null) }
    var models by remember { mutableStateOf<List<GeminiModel>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    // Start the prompt editor from the stored value once it has loaded.
    LaunchedEffect(settings.verificationPrompt) { if (promptInput == null) promptInput = settings.verificationPrompt }

    fun loadModels() {
        scope.launch {
            val key = container.settings.apiKey()
            if (key == null) { status = "Save an API key first."; return@launch }
            loading = true
            status = try {
                models = container.gemini.listModels(key)
                val current = container.settings.settings.first().geminiModel
                val chosen = pickModel(models, current)
                if (chosen != null && chosen != current) container.settings.setModel(chosen)
                when {
                    chosen == null -> "Key works, but no usable models were found."
                    chosen != current -> "Key works. \"$current\" is not available, switched to $chosen."
                    else -> "Key works. ${models.size} models available."
                }
            } catch (e: GeminiException) {
                when (e.kind) {
                    GeminiException.Kind.Auth -> "Google rejected this key."
                    GeminiException.Kind.Network -> "No connection."
                    else -> "Could not load models (${e.kind})."
                }
            }
            loading = false
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("API key")
        OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            label = { Text(if (settings.hasApiKey) "Saved (enter a new key to replace)" else "Paste your Gemini API key") },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = keyInput.isNotBlank(),
                onClick = { scope.launch { container.settings.setApiKey(keyInput); keyInput = ""; loadModels() } },
            ) { Text("Save and test") }
            if (settings.hasApiKey) {
                OutlinedButton(onClick = { scope.launch { container.settings.setApiKey(""); models = emptyList(); status = "Key removed." } }) {
                    Text("Remove")
                }
            }
        }

        SectionTitle("Model")
        Text("Selected: ${settings.geminiModel}", style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(enabled = settings.hasApiKey && !loading, onClick = ::loadModels) {
            Text(if (loading) "Loading…" else "Load available models")
        }
        models.forEach { model ->
            Row(
                Modifier.fillMaxWidth().clickable { scope.launch { container.settings.setModel(model.id) } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = model.id == settings.geminiModel, onClick = null)
                Column(Modifier.padding(start = 8.dp)) {
                    Text(model.displayName, style = MaterialTheme.typography.bodyLarge)
                    Text(model.id, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        settings.lastJudgeError?.let {
            Text("Last verification failed: $it Reflections are let through until this is fixed.", color = MaterialTheme.colorScheme.error)
        }

        SectionTitle("Default verification prompt")
        Text(
            "Instructions for the AI that decides whether a reflection is genuine. Used by every rule that does not set its own verification prompt.",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = promptInput ?: "",
            onValueChange = { promptInput = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !promptInput.isNullOrBlank() && promptInput != settings.verificationPrompt,
                onClick = { scope.launch { container.settings.setVerificationPrompt(promptInput.orEmpty().trim()) } },
            ) { Text("Save prompt") }
            OutlinedButton(onClick = {
                promptInput = AppSettings.DEFAULT_VERIFICATION_PROMPT
                scope.launch { container.settings.setVerificationPrompt(AppSettings.DEFAULT_VERIFICATION_PROMPT) }
            }) { Text("Reset") }
        }
        var testing by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { testing = true }, modifier = Modifier.fillMaxWidth()) { Text("Test this prompt with examples") }
        if (testing) PromptTesterDialog(promptInput.orEmpty(), "", { testing = false })
    }
}
