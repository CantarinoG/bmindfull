package com.bmindfull.app.ui

import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bmindfull.app.BMindfullApp
import com.bmindfull.app.data.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class InstalledApp(val packageName: String, val label: String, val icon: Drawable)

/** Pick the apps that stay reachable from inside the block. */
@Composable
fun AllowedAppsScreen() {
    val context = LocalContext.current
    val container = (context.applicationContext as BMindfullApp).container
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.packageName to it }
                .distinctBy { it.first }
                .filter { it.first != context.packageName }
                .map { (pkg, info) -> InstalledApp(pkg, info.loadLabel(pm).toString(), info.loadIcon(pm)) }
                .sortedBy { it.label.lowercase() }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Text("Essential apps", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 12.dp))
        Text(
            "These stay reachable from the block screen (phone, maps, ...). Needs Usage access to work.",
            style = MaterialTheme.typography.bodyMedium,
        )
        val list = apps
        if (list == null) {
            Text("Loading…", modifier = Modifier.padding(top = 16.dp))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 8.dp)) {
                items(list, key = { it.packageName }) { app ->
                    val checked = app.packageName in settings.allowedApps
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            scope.launch {
                                container.settings.setAllowedApps(
                                    if (checked) settings.allowedApps - app.packageName else settings.allowedApps + app.packageName,
                                )
                            }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(app.icon.toBitmap(96, 96).asImageBitmap(), null, Modifier.size(40.dp))
                        Text(app.label, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        Checkbox(checked = checked, onCheckedChange = null)
                    }
                }
            }
        }
    }
}
