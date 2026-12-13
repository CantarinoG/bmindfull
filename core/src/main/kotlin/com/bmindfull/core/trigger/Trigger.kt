package com.bmindfull.core.trigger

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** Whether a single trigger currently holds, and if so, a human-readable reason. */
sealed interface TriggerState {
    data object Inactive : TriggerState
    data class Active(val message: String) : TriggerState
}

/** Persisted configuration of one trigger instance: which plugin, and its parameters. */
@Serializable
data class TriggerSpec(
    val typeId: String,
    val params: Map<String, String> = emptyMap(),
)

/**
 * A kind of trigger (time, battery, connectivity, ...). New kinds are added by
 * implementing this interface and registering it in a [TriggerRegistry].
 *
 * Plugins live in the platform layer when they need platform APIs; this contract stays
 * platform-independent so the rules engine can be shared.
 */
interface TriggerPlugin {
    /** Stable identifier stored in [TriggerSpec.typeId]. */
    val typeId: String

    /** Name shown when picking a trigger type. */
    val displayName: String

    /** Emits the trigger's state whenever it changes, for the given configuration. */
    fun observe(params: Map<String, String>): Flow<TriggerState>
}
