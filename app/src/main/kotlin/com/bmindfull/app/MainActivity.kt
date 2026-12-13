package com.bmindfull.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.bmindfull.app.ui.AllowedAppsScreen
import com.bmindfull.app.ui.GeminiSettingsScreen
import com.bmindfull.app.ui.HistoryScreen
import com.bmindfull.app.ui.HomeScreen
import com.bmindfull.app.ui.SettingsScreen
import com.bmindfull.app.ui.SetupChecklistScreen
import com.bmindfull.app.ui.rules.RuleEditorScreen
import com.bmindfull.app.ui.rules.RulesScreen
import com.bmindfull.app.ui.theme.BMindfullTheme

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Filled.Home),
    Rules("rules", "Rules", Icons.Filled.Edit),
    History("history", "History", Icons.AutoMirrored.Filled.List),
    Settings("settings", "Settings", Icons.Filled.Settings),
}

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            BMindfullTheme {
                var screen by rememberSaveable { mutableStateOf("home") }
                val tab = Tab.entries.firstOrNull { it.route == screen }
                BackHandler(enabled = screen != "home") {
                    screen = when {
                        screen.startsWith("rule:") -> "rules"
                        screen in setOf("gemini", "apps", "setup") -> "settings"
                        else -> "home"
                    }
                }
                val title = when {
                    tab != null -> if (tab == Tab.Home) "bmindfull" else tab.label
                    screen == "gemini" -> "Gemini"
                    screen == "apps" -> "Essential apps"
                    screen == "setup" -> "Setup checklist"
                    screen == "rule:new" -> "New rule"
                    else -> "Edit rule"
                }
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        TopAppBar(
                            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                            navigationIcon = {
                                if (tab == null) IconButton(onClick = {
                                    screen = when {
                                        screen.startsWith("rule:") -> "rules"
                                        else -> "settings"
                                    }
                                }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                        )
                    },
                    bottomBar = {
                        if (tab != null) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Tab.entries.forEach { t ->
                                NavigationBarItem(
                                    selected = t == tab,
                                    onClick = { screen = t.route },
                                    icon = { Icon(t.icon, t.label) },
                                    label = { Text(t.label) },
                                    colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                                )
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
                        when (screen) {
                            "home" -> HomeScreen(
                                onOpenSetup = { screen = "setup" },
                                onOpenRules = { screen = "rules" },
                                onOpenGemini = { screen = "gemini" },
                            )
                            "rules" -> RulesScreen(onEdit = { screen = "rule:${it ?: "new"}" })
                            "history" -> HistoryScreen()
                            "settings" -> SettingsScreen(
                                onOpenGemini = { screen = "gemini" },
                                onOpenApps = { screen = "apps" },
                                onOpenSetup = { screen = "setup" },
                            )
                            "gemini" -> GeminiSettingsScreen()
                            "apps" -> AllowedAppsScreen()
                            "setup" -> SetupChecklistScreen()
                            else -> RuleEditorScreen(
                                ruleId = screen.removePrefix("rule:").takeIf { it != "new" },
                                onDone = { screen = "rules" },
                            )
                        }
                    }
                }
            }
        }
    }
}
