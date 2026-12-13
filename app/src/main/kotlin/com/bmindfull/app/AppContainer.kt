package com.bmindfull.app

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.preferencesDataStore
import com.bmindfull.app.data.AndroidKeystoreCipher
import com.bmindfull.app.data.AppDatabase
import com.bmindfull.app.data.ReflectionRepository
import com.bmindfull.app.data.RuleRepository
import com.bmindfull.app.data.SettingsRepository
import com.bmindfull.app.system.Monitor
import com.bmindfull.app.system.BlockCoordinator
import com.bmindfull.app.overlay.OverlayBlockScreen
import com.bmindfull.app.system.HttpUrlConnectionTransport
import com.bmindfull.core.ai.GeminiClient
import com.bmindfull.core.ai.GeminiJudge
import com.bmindfull.core.engine.RuleEngine
import com.bmindfull.core.trigger.TriggerRegistry

private val Context.settingsStore by preferencesDataStore(name = "settings")

/** Hand-rolled dependency container; lives as long as the process. */
class AppContainer(context: Context) {
    private val database = AppDatabase.create(context)

    val rules = RuleRepository(database.ruleDao())
    val reflections = ReflectionRepository(database.reflectionDao())
    val settings = SettingsRepository(context.settingsStore, AndroidKeystoreCipher())

    /** Trigger plugins are registered here as they are added. */
    val triggerRegistry = TriggerRegistry(emptyList())
    val engine = RuleEngine(triggerRegistry) { System.currentTimeMillis() }

    private val screen = OverlayBlockScreen(context, settings)

    val gemini = GeminiClient(HttpUrlConnectionTransport())
    private val judge = GeminiJudge(gemini, settings::geminiConfig) { Log.w("Gemini", "No verdict: ${it.message}") }

    val coordinator = BlockCoordinator(rules, reflections, engine, screen, judge)
    val monitor = Monitor(rules, engine, coordinator)
}
