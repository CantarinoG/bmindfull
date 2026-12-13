package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.Capability
import com.bmindfull.core.trigger.ParamSpec
import com.bmindfull.core.trigger.Params
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.Duration.Companion.seconds

data class NotificationEvent(val packageName: String, val appLabel: String)

/** Pulses when a notification arrives from one of the chosen apps. */
class NotificationTrigger(private val events: () -> Flow<NotificationEvent>) : TriggerPlugin {
    override val typeId = TYPE
    override val displayName = "Notification from an app"
    override val needs = setOf(Capability.NotificationAccess)
    override val paramSpecs = listOf(
        ParamSpec("apps", "Apps", ParamSpec.Kind.Apps, hint = "A notification from any of these triggers the rule."),
    )

    override fun observe(params: Map<String, String>): Flow<TriggerState> {
        val apps = Params(params).set("apps")
        return events().filter { it.packageName in apps }.transformLatest { event ->
            emit(TriggerState.Active("New notification from ${event.appLabel}"))
            delay(PULSE)
            emit(TriggerState.Inactive)
        }
    }

    companion object {
        const val TYPE = "notification"
        val PULSE = 60.seconds
    }
}
