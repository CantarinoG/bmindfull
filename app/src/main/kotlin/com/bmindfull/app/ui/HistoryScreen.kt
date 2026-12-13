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
import androidx.compose.material3.Card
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

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Text("History", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 12.dp))
        val list = items
        when {
            list == null -> Text("Loading…")
            list.isEmpty() -> Text("Nothing yet. Blocks and your reflections will show up here.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(list, key = { it.id }) { HistoryCard(it) }
            }
        }
    }
}

@Composable
private fun HistoryCard(r: Reflection) {
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text(r.ruleName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(statusLabel(r.status), style = MaterialTheme.typography.labelLarge)
            }
            Text(format.format(Date(r.createdAtMillis)), style = MaterialTheme.typography.bodySmall)
            r.reasons.forEach { Text("• ${it.message}", style = MaterialTheme.typography.bodyMedium) }
            if (r.viaVoice) Text("🎤 Voice reflection", style = MaterialTheme.typography.labelMedium)
            when {
                r.text != null -> Text("“${r.text}”", style = MaterialTheme.typography.bodyMedium)
                r.viaVoice -> Text("(recording not transcribed yet)", style = MaterialTheme.typography.bodySmall)
            }
            r.verdictNote?.let { Text("AI: $it", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

internal fun statusLabel(status: ReflectionStatus) = when (status) {
    ReflectionStatus.Blocked -> "Blocked"
    ReflectionStatus.PendingVerification -> "Awaiting check"
    ReflectionStatus.Accepted -> "✓ Accepted"
    ReflectionStatus.Rejected -> "✗ Rejected"
}
