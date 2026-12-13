package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.ParamSpec
import com.bmindfull.core.trigger.Params
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.Duration.Companion.seconds

/** Holds once the device has been without internet for a few seconds (ignores brief blips). */
class ConnectivityTrigger(private val online: () -> Flow<Boolean>) : TriggerPlugin {
    override val typeId = TYPE
    override val displayName = "No internet"
    override val paramSpecs = listOf(
        ParamSpec("afterSeconds", "Offline for at least (seconds)", ParamSpec.Kind.Integer, "15"),
    )

    override fun observe(params: Map<String, String>): Flow<TriggerState> {
        val grace = Params(params).int("afterSeconds", 15).coerceAtLeast(0).seconds
        return online().distinctUntilChanged().transformLatest { isOnline ->
            if (isOnline) {
                emit(TriggerState.Inactive)
            } else {
                delay(grace)
                emit(TriggerState.Active("No internet connection"))
            }
        }
    }

    companion object {
        const val TYPE = "connectivity"
    }
}
