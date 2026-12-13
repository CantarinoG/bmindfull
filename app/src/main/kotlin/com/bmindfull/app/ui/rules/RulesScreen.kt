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
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import com.bmindfull.app.ui.theme.Palette
import com.bmindfull.app.ui.theme.Panel
import com.bmindfull.app.ui.theme.Pill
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

    Box(Modifier.fillMaxSize()) {
        val list = rules
        when {
            list == null -> Text("Loading…", Modifier.padding(16.dp))
            list.isEmpty() -> Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("No rules yet", style = MaterialTheme.typography.titleLarge)
                Text(
                    "A rule decides when the block screen appears and what you have to reflect on.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            ) {
                items(list, key = { it.id }) { rule ->
                    Panel(Modifier.fillMaxWidth().alpha(if (rule.enabled) 1f else 0.55f), onClick = { onEdit(rule.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(rule.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { scope.launch { container.rules.save(rule.copy(enabled = it)) } },
                            )
                        }
                        Text(rule.condition.describe(label), style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Pill("${rule.cooldown.inWholeMinutes} min cooldown", Palette.Accent)
                            Pill("min ${rule.minReflectionLength} chars", Palette.TextSecondary)
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { onEdit(null) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("New rule") },
        )
    }
}
