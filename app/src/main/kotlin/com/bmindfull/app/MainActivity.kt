package com.bmindfull.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.bmindfull.core.AppInfo
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as BMindfullApp).container
        setContent {
            // Temporary smoke check that persistence is wired up; replaced by real UI later.
            var status by remember { mutableStateOf("loading…") }
            LaunchedEffect(Unit) {
                val rules = container.rules.observeAll().first().size
                val settings = container.settings.settings.first()
                container.settings.setApiKey("smoke")
                val keyOk = container.settings.apiKey() == "smoke"
                container.settings.setApiKey("")
                status = "rules=$rules model=${settings.geminiModel} keystore=${if (keyOk) "ok" else "FAIL"}"
            }
            MaterialTheme {
                Text("${AppInfo.NAME}\n$status")
            }
        }
    }
}
