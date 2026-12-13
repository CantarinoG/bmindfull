package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.ParamSpec
import com.bmindfull.core.trigger.Params
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Fires every X minutes while being watched. It is a short pulse (so a rule that combines it
 * with other triggers still has a moment where both hold), and the next pulse is a full
 * interval later.
 */
class TimeTrigger : TriggerPlugin {
    override val typeId = TYPE
    override val displayName = "Every X minutes"
    override val paramSpecs = listOf(
        ParamSpec("minutes", "Interval (minutes)", ParamSpec.Kind.Integer, "30"),
    )

    override fun observe(params: Map<String, String>): Flow<TriggerState> {
        val interval = Params(params).int("minutes", 30).coerceAtLeast(1).minutes
        val pulse = minOf(PULSE, interval / 2)
        return flow {
            emit(TriggerState.Inactive)
            while (true) {
                delay(interval)
                emit(TriggerState.Active("It has been ${interval.inWholeMinutes} minutes"))
                delay(pulse)
                emit(TriggerState.Inactive)
            }
        }
    }

    companion object {
        const val TYPE = "time"
        val PULSE = 60.seconds
    }
}
