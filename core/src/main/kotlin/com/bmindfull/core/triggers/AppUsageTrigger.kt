package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.Capability
import com.bmindfull.core.trigger.ParamSpec
import com.bmindfull.core.trigger.Params
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The app currently in front, with what is known about the user's history with it. */
data class ForegroundApp(
    val packageName: String,
    val label: String,
    val installedAtMillis: Long,
    /** Minutes spent in the app over the recent past (the platform decides how far back). */
    val recentUsageMinutes: Long,
)

/**
 * Holds while an app you just installed, or rarely use, is in front. Pass `null` from the
 * source when nothing relevant is in front (home screen, system UI, this app).
 */
class AppUsageTrigger(
    private val foreground: () -> Flow<ForegroundApp?>,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : TriggerPlugin {
    override val typeId = TYPE
    override val displayName = "New or rarely used app"
    override val needs = setOf(Capability.UsageAccess)
    override val paramSpecs = listOf(
        ParamSpec("newWithinDays", "Installed within (days, 0 = off)", ParamSpec.Kind.Integer, "7"),
        ParamSpec("rarelyUsedMinutes", "Used less than (minutes in 30 days, 0 = off)", ParamSpec.Kind.Integer, "10"),
        ParamSpec("ignore", "Apps to ignore", ParamSpec.Kind.Apps, hint = "These never trigger this."),
    )

    override fun observe(params: Map<String, String>): Flow<TriggerState> {
        val p = Params(params)
        val newDays = p.int("newWithinDays", 7)
        val rarely = p.int("rarelyUsedMinutes", 10)
        val ignored = p.set("ignore")
        return foreground().map { app ->
            when {
                app == null || app.packageName in ignored -> TriggerState.Inactive
                newDays > 0 && ageDays(app) < newDays ->
                    TriggerState.Active("${app.label} was installed ${ageText(app)}")
                rarely > 0 && app.recentUsageMinutes < rarely ->
                    TriggerState.Active("You rarely use ${app.label}")
                else -> TriggerState.Inactive
            }
        }.distinctUntilChanged()
    }

    private fun ageDays(app: ForegroundApp) = (nowMillis() - app.installedAtMillis) / DAY_MILLIS

    private fun ageText(app: ForegroundApp) = when (val days = ageDays(app)) {
        0L -> "today"
        1L -> "yesterday"
        else -> "$days days ago"
    }

    companion object {
        const val TYPE = "app_usage"
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    }
}
