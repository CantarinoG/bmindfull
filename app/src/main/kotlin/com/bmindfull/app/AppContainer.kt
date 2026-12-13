package com.bmindfull.app

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.bmindfull.app.data.AndroidKeystoreCipher
import com.bmindfull.app.data.AppDatabase
import com.bmindfull.app.data.ReflectionRepository
import com.bmindfull.app.data.RuleRepository
import com.bmindfull.app.data.SettingsRepository
import com.bmindfull.app.system.Monitor
import com.bmindfull.app.system.BlockCoordinator
import com.bmindfull.app.overlay.OverlayBlockScreen
import com.bmindfull.core.reflection.ReflectionJudge
import com.bmindfull.core.reflection.Verdict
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

    // Placeholder until the Gemini judge (step 6): accepts anything that meets the minimum length.
    private val judge = ReflectionJudge { _, _ -> Verdict.Accepted }

    val coordinator = BlockCoordinator(rules, reflections, engine, screen, judge)
    val monitor = Monitor(rules, engine, coordinator)
}
