package com.bmindfull.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.bmindfull.app.ui.theme.Palette
import com.bmindfull.app.ui.theme.Panel
import com.bmindfull.app.ui.theme.Pill
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bmindfull.app.BMindfullApp
import com.bmindfull.core.reflection.Reflection
import com.bmindfull.core.reflection.ReflectionStatus
import java.text.DateFormat
import java.util.Date

/** Every block and what was written in response, newest first. */
@Composable
fun HistoryScreen() {
    val context = LocalContext.current
    val container = (context.applicationContext as BMindfullApp).container
    val items by container.reflections.observeAll().collectAsStateWithLifecycle(null)

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val list = items
        when {
            list == null -> Text("Loading…")
            list.isEmpty() -> Text("Nothing yet. Blocks and your reflections will show up here.", Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
                items(list, key = { it.id }) { HistoryCard(it) }
            }
        }
    }
}

@Composable
private fun HistoryCard(r: Reflection) {
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val (label, color) = when (r.status) {
        ReflectionStatus.Accepted -> "Accepted" to Palette.Success
        ReflectionStatus.Rejected -> "Rejected" to Palette.Danger
        ReflectionStatus.PendingVerification -> "Awaiting check" to Palette.Warning
        ReflectionStatus.Blocked -> "Blocked" to Palette.TextSecondary
        ReflectionStatus.Dismissed -> "Test: closed" to Palette.Accent
    }
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(r.ruleName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Pill(label, color)
        }
        Text(format.format(Date(r.createdAtMillis)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        r.reasons.forEach { Text("• ${it.message}", style = MaterialTheme.typography.bodyMedium) }
        if (r.viaVoice) Pill("Voice", Palette.Accent)
        when {
            r.text != null -> Text("“${r.text}”", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            r.viaVoice -> Text("(recording not transcribed yet)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        r.verdictNote?.let { Text("AI: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

internal fun statusLabel(status: ReflectionStatus) = when (status) {
    ReflectionStatus.Blocked -> "Blocked"
    ReflectionStatus.Dismissed -> "Closed (test mode)"
    ReflectionStatus.PendingVerification -> "Awaiting check"
    ReflectionStatus.Accepted -> "✓ Accepted"
    ReflectionStatus.Rejected -> "✗ Rejected"
}
