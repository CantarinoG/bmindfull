package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.ParamSpec
import com.bmindfull.core.trigger.Params
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlin.math.abs

/** One accelerometer reading: [magnitude] is the length of the acceleration vector in m/s². */
data class MotionSample(val timeMillis: Long, val magnitude: Double)

/** Holds while the phone has been shaking or moving a lot over the last few seconds. */
class MotionTrigger(private val samples: () -> Flow<MotionSample>) : TriggerPlugin {
    override val typeId = TYPE
    override val displayName = "Phone moving a lot"
    override val paramSpecs = listOf(
        ParamSpec("threshold", "Intensity (m/s², walking ≈ 2–4)", ParamSpec.Kind.Decimal, "3.0"),
        ParamSpec("seconds", "Averaged over (seconds)", ParamSpec.Kind.Integer, "15"),
    )

    override fun observe(params: Map<String, String>): Flow<TriggerState> {
        val p = Params(params)
        val threshold = p.double("threshold", 3.0)
        val windowMillis = p.int("seconds", 15).coerceAtLeast(2) * 1000L
        return flow {
            val window = ArrayDeque<MotionSample>()
            samples().collect { sample ->
                window.addLast(sample)
                while (window.isNotEmpty() && sample.timeMillis - window.first().timeMillis > windowMillis) window.removeFirst()
                // Judge only once there is a reasonably full window, so one jolt is not "moving a lot".
                val span = sample.timeMillis - window.first().timeMillis
                emit(
                    if (window.size >= MIN_SAMPLES && span >= windowMillis / 2) {
                        val intensity = window.map { abs(it.magnitude - GRAVITY) }.average()
                        if (intensity > threshold) TriggerState.Active("The phone is moving a lot") else TriggerState.Inactive
                    } else TriggerState.Inactive,
                )
            }
        }.distinctUntilChanged()
    }

    companion object {
        const val TYPE = "motion"
        const val GRAVITY = 9.81
        private const val MIN_SAMPLES = 5
    }
}
