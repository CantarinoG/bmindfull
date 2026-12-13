package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.Capability
import com.bmindfull.core.trigger.ParamSpec
import com.bmindfull.core.trigger.Params
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

data class NotificationEvent(val packageName: String, val appLabel: String)

/**
 * Pulses when at least `count` notifications from the chosen apps arrive within `windowMinutes`
 * (counted across all chosen apps together). With the defaults, a single notification is enough.
 */
class NotificationTrigger(
    private val events: () -> Flow<NotificationEvent>,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : TriggerPlugin {
    override val typeId = TYPE
    override val displayName = "Notifications from apps"
    override val needs = setOf(Capability.NotificationAccess)
    override val paramSpecs = listOf(
        ParamSpec("apps", "Apps", ParamSpec.Kind.Apps, hint = "Notifications from any of these are counted together."),
        ParamSpec("count", "Notifications needed", ParamSpec.Kind.Integer, "1"),
        ParamSpec("windowMinutes", "Within (minutes)", ParamSpec.Kind.Integer, "10", hint = "Ignored when 1 notification is enough."),
    )

    override fun observe(params: Map<String, String>): Flow<TriggerState> {
        val p = Params(params)
        val apps = p.set("apps")
        val needed = p.int("count", 1).coerceAtLeast(1)
        val windowMillis = p.int("windowMinutes", 10).coerceAtLeast(1) * 60_000L

        return channelFlow {
            val recent = ArrayDeque<Pair<Long, String>>() // arrival time, app label
            var pulse: Job? = null
            events().collect { event ->
                if (event.packageName !in apps) return@collect
                val now = nowMillis()
                recent.addLast(now to event.appLabel)
                while (recent.isNotEmpty() && now - recent.first().first > windowMillis) recent.removeFirst()
                if (recent.size < needed) return@collect

                val message = if (needed == 1) "New notification from ${event.appLabel}" else {
                    val labels = recent.map { it.second }.distinct().joinToString(", ")
                    "${recent.size} notifications in ${(now - recent.first().first) / 60_000 + 1} min ($labels)"
                }
                recent.clear() // The next pulse needs a fresh batch.
                pulse?.cancel()
                send(TriggerState.Active(message))
                pulse = launch {
                    delay(PULSE)
                    send(TriggerState.Inactive)
                }
            }
        }
    }

    companion object {
        const val TYPE = "notification"
        val PULSE = 60.seconds
    }
}
