package com.bmindfull.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.bmindfull.app.ui.AllowedAppsScreen
import com.bmindfull.app.ui.GeminiSettingsScreen
import com.bmindfull.app.ui.HistoryScreen
import com.bmindfull.app.ui.SetupScreen
import com.bmindfull.app.ui.rules.RuleEditorScreen
import com.bmindfull.app.ui.rules.RulesScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var screen by rememberSaveable { mutableStateOf("setup") }
                BackHandler(enabled = screen != "setup") { screen = if (screen.startsWith("rule:")) "rules" else "setup" }
                Surface {
                    when (screen) {
                        "apps" -> AllowedAppsScreen()
                        "gemini" -> GeminiSettingsScreen()
                        "history" -> HistoryScreen()
                        "rules" -> RulesScreen(onEdit = { screen = "rule:${it ?: "new"}" })
                        else -> if (screen.startsWith("rule:")) {
                            RuleEditorScreen(
                                ruleId = screen.removePrefix("rule:").takeIf { it != "new" },
                                onDone = { screen = "rules" },
                            )
                        } else SetupScreen(
                            onOpenAllowedApps = { screen = "apps" },
                            onOpenGemini = { screen = "gemini" },
                            onOpenHistory = { screen = "history" },
                            onOpenRules = { screen = "rules" },
                        )
                    }
                }
            }
        }
    }
}
