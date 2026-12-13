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
import com.bmindfull.app.system.Connectivity
import com.bmindfull.app.triggers.BatterySource
import com.bmindfull.app.triggers.AppUsageSource
import com.bmindfull.app.triggers.LocationSource
import com.bmindfull.app.triggers.MotionSource
import com.bmindfull.app.triggers.NotificationBus
import com.bmindfull.core.triggers.AppUsageTrigger
import com.bmindfull.core.triggers.MotionTrigger
import com.bmindfull.core.triggers.NotificationTrigger
import com.bmindfull.core.triggers.LocationTrigger
import com.bmindfull.core.triggers.BatteryTrigger
import com.bmindfull.core.triggers.ConnectivityTrigger
import com.bmindfull.core.triggers.TimeTrigger
import com.bmindfull.app.system.LocalAudioFiles
import com.bmindfull.app.overlay.OverlayBlockScreen
import com.bmindfull.app.system.HttpUrlConnectionTransport
import com.bmindfull.core.ai.GeminiClient
import com.bmindfull.core.ai.GeminiException
import com.bmindfull.core.ai.GeminiJudge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    val triggerRegistry = TriggerRegistry(
        listOf(
            TimeTrigger(),
            BatteryTrigger { BatterySource.status(context) },
            ConnectivityTrigger { Connectivity.online(context) },
            LocationTrigger { LocationSource.fixes(context) },
            AppUsageTrigger({ AppUsageSource.foreground(context) }),
            NotificationTrigger { NotificationBus.events },
            MotionTrigger { MotionSource.samples(context) },
        ),
    )
    val engine = RuleEngine(triggerRegistry, { rule, error ->
        Log.w("RuleEngine", "Rule \"${rule.name}\" failed and was skipped: ${error.message}")
    }) { System.currentTimeMillis() }

    private val audioFiles = LocalAudioFiles()
    private val screen = OverlayBlockScreen(context, settings, audioFiles)

    val gemini = GeminiClient(HttpUrlConnectionTransport())
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val judge = GeminiJudge(
        gemini,
        settings::geminiConfig,
        onError = {
            Log.w("Gemini", "No verdict: ${it.message}")
            appScope.launch { settings.setLastJudgeError(describe(it)) }
        },
        onSuccess = { appScope.launch { settings.setLastJudgeError(null) } },
    )

    val coordinator = BlockCoordinator(rules, reflections, engine, screen, judge, audioFiles, { settings.settings.first().testMode })
    val monitor = Monitor(rules, engine, coordinator)

    private fun describe(e: Exception): String = when ((e as? GeminiException)?.kind) {
        GeminiException.Kind.Auth -> "Google rejected the API key."
        GeminiException.Kind.Network -> "No connection to Gemini."
        GeminiException.Kind.RateLimited -> "Gemini rate limit or quota reached."
        GeminiException.Kind.Server -> "Gemini had a server error."
        GeminiException.Kind.BadRequest -> "Gemini refused the request (is the selected model still available?)."
        else -> "Gemini sent an unreadable answer."
    }
}
