package com.bmindfull.app

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.bmindfull.app.data.AndroidKeystoreCipher
import com.bmindfull.app.data.AppDatabase
import com.bmindfull.app.data.ReflectionRepository
import com.bmindfull.app.data.RuleRepository
import com.bmindfull.app.data.SettingsRepository
import com.bmindfull.app.system.Monitor
import com.bmindfull.app.system.RecordingFiringHandler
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
    val monitor = Monitor(rules, engine, RecordingFiringHandler(reflections))
}
