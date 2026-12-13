package com.bmindfull.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bmindfull.app.BMindfullApp
import com.bmindfull.app.ui.theme.Palette
import com.bmindfull.app.ui.theme.Panel
import com.bmindfull.app.ui.theme.Pill
import com.bmindfull.core.reflection.Submission
import com.bmindfull.core.reflection.Verdict
import com.bmindfull.core.rule.Condition
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.trigger.TriggerSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface Outcome {
    data object Checking : Outcome
    data object Accepted : Outcome
    data class Rejected(val note: String) : Outcome
    data class Unavailable(val why: String?) : Outcome
}

private class Example(initial: String = "") {
    var text by mutableStateOf(initial)
    var outcome by mutableStateOf<Outcome?>(null)
}

/**
 * Try a verification prompt on made-up reflections without blocking anything or saving anything.
 * A blank [verificationPrompt] tests the default one from the Gemini settings.
 */
@Composable
fun PromptTesterDialog(verificationPrompt: String, reflectionPrompt: String, onDismiss: () -> Unit) {
    val container = (LocalContext.current.applicationContext as BMindfullApp).container
    val scope = rememberCoroutineScope()
    val examples = remember { mutableStateListOf(Example()) }
    var running by remember { mutableStateOf(false) }

    // Minimum length is the app's business, not the prompt's, so it is not part of this test.
    val rule = Rule(
        id = "prompt-test", name = "Prompt test", condition = Condition.Leaf("x", TriggerSpec("test")),
        reflectionPrompt = reflectionPrompt, verificationPrompt = verificationPrompt, minReflectionLength = 0,
    )

    fun runAll() {
        if (running) return
        running = true
        scope.launch {
            examples.filter { it.text.isNotBlank() }.forEach { it.outcome = Outcome.Checking }
            for (example in examples.toList()) {
                if (example.text.isBlank()) continue
                val text = example.text
                val verdict = container.judge.judge(rule, Submission.Text(text.trim()))
                example.outcome = when (verdict) {
                    is Verdict.Accepted -> Outcome.Accepted
                    is Verdict.Rejected -> Outcome.Rejected(verdict.note)
                    Verdict.Unavailable -> Outcome.Unavailable(container.settings.settings.first().lastJudgeError)
                }
            }
            running = false
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Test this verification prompt", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Write example reflections, good and bad, and see whether the prompt accepts them. " +
                        "Nothing is saved or blocked. Each run uses your Gemini key.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    examples.forEachIndexed { index, example ->
                        Panel(Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = example.text,
                                onValueChange = { example.text = it; example.outcome = null },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3,
                                label = { Text("Example ${index + 1}") },
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                when (val outcome = example.outcome) {
                                    null -> {}
                                    Outcome.Checking -> Pill("Checking…", Palette.Accent)
                                    Outcome.Accepted -> Pill("Accepted", Palette.Success)
                                    is Outcome.Rejected -> Pill("Rejected", Palette.Danger)
                                    is Outcome.Unavailable -> Pill("Could not be judged", Palette.Warning)
                                }
                                Row(Modifier.weight(1f)) {}
                                if (examples.size > 1) TextButton(onClick = { examples.removeAt(index) }) { Text("Remove") }
                            }
                            when (val outcome = example.outcome) {
                                is Outcome.Rejected -> Text(outcome.note, style = MaterialTheme.typography.bodyMedium)
                                is Outcome.Unavailable -> Text(
                                    outcome.why ?: "Check your Gemini key, model and connection.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                else -> {}
                            }
                        }
                    }
                    OutlinedButton(onClick = { examples += Example() }, modifier = Modifier.fillMaxWidth()) { Text("+ Add example") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = ::runAll,
                        enabled = !running && examples.any { it.text.isNotBlank() },
                        modifier = Modifier.weight(1f),
                    ) { Text(if (running) "Running…" else "Run all") }
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Close") }
                }
            }
        }
    }
}
