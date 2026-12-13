package com.bmindfull.app.ui.rules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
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
import com.bmindfull.core.rule.describe
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

@Composable
fun RulesScreen(onEdit: (String?) -> Unit) {
    val container = (LocalContext.current.applicationContext as BMindfullApp).container
    val rules by container.rules.observeAll().collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    val label = { typeId: String -> container.triggerRegistry.find(typeId)?.displayName ?: typeId }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Rules", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Button(onClick = { onEdit(null) }) { Text("New rule") }
        }
        val list = rules
        when {
            list == null -> Text("Loading…")
            list.isEmpty() -> Text("No rules yet. A rule decides when the block screen appears.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(list, key = { it.id }) { rule ->
                    Card(Modifier.fillMaxWidth().clickable { onEdit(rule.id) }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(rule.name, style = MaterialTheme.typography.titleMedium)
                                Text(rule.condition.describe(label), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Cooldown ${rule.cooldown.inWholeMinutes} min · min ${rule.minReflectionLength} characters",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { scope.launch { container.rules.save(rule.copy(enabled = it)) } },
                            )
                        }
                    }
                }
            }
        }
    }
}
