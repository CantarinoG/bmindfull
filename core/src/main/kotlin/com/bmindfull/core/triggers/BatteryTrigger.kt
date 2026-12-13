package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.ParamSpec
import com.bmindfull.core.trigger.Params
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

data class BatteryStatus(val percent: Int, val charging: Boolean)

/** Holds while the battery is at or below a threshold (optionally ignoring when charging). */
class BatteryTrigger(private val status: () -> Flow<BatteryStatus>) : TriggerPlugin {
    override val typeId = TYPE
    override val displayName = "Low battery"
    override val paramSpecs = listOf(
        ParamSpec("below", "At or below (%)", ParamSpec.Kind.Integer, "15"),
        ParamSpec("ignoreWhenCharging", "Ignore while charging", ParamSpec.Kind.Flag, "true"),
    )

    override fun observe(params: Map<String, String>): Flow<TriggerState> {
        val p = Params(params)
        val below = p.int("below", 15)
        val ignoreCharging = p.bool("ignoreWhenCharging", true)
        return status().map { s ->
            if (s.percent <= below && !(ignoreCharging && s.charging)) TriggerState.Active("Battery is at ${s.percent}%")
            else TriggerState.Inactive
        }.distinctUntilChanged()
    }

    companion object {
        const val TYPE = "battery"
    }
}
