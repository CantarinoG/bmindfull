package com.bmindfull.core.rule

import com.bmindfull.core.trigger.TriggerSpec
import com.bmindfull.core.trigger.TriggerState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Why a rule fired: the specific trigger that held, so the overlay can show it. */
@Serializable
data class TriggerReason(val leafId: String, val typeId: String, val message: String)

sealed interface Evaluation {
    data object Inactive : Evaluation
    data class Active(val reasons: List<TriggerReason>) : Evaluation
}

/** AND/OR tree over triggers. */
@Serializable
sealed interface Condition {
    /** A single trigger. [id] must be unique within a rule. */
    @Serializable
    @SerialName("leaf")
    data class Leaf(val id: String, val trigger: TriggerSpec) : Condition

    @Serializable
    @SerialName("and")
    data class And(val children: List<Condition>) : Condition {
        init { require(children.isNotEmpty()) { "And needs at least one child" } }
    }

    @Serializable
    @SerialName("or")
    data class Or(val children: List<Condition>) : Condition {
        init { require(children.isNotEmpty()) { "Or needs at least one child" } }
    }

    fun leaves(): List<Leaf> = when (this) {
        is Leaf -> listOf(this)
        is And -> children.flatMap { it.leaves() }
        is Or -> children.flatMap { it.leaves() }
    }

    /**
     * Evaluates against current leaf states (keyed by [Leaf.id]; a missing leaf counts as
     * inactive). For Or, only the branches that actually hold contribute reasons.
     */
    fun evaluate(states: Map<String, TriggerState>): Evaluation = when (this) {
        is Leaf -> when (val s = states[id]) {
            is TriggerState.Active -> Evaluation.Active(listOf(TriggerReason(id, trigger.typeId, s.message)))
            else -> Evaluation.Inactive
        }
        is And -> {
            val results = children.map { it.evaluate(states) }
            if (results.all { it is Evaluation.Active }) {
                Evaluation.Active(results.flatMap { (it as Evaluation.Active).reasons })
            } else Evaluation.Inactive
        }
        is Or -> {
            val active = children.map { it.evaluate(states) }.filterIsInstance<Evaluation.Active>()
            if (active.isEmpty()) Evaluation.Inactive else Evaluation.Active(active.flatMap { it.reasons })
        }
    }

    fun toJson(): String = codec.encodeToString(serializer(), this)

    companion object {
        private val codec = Json { ignoreUnknownKeys = true }

        fun fromJson(text: String): Condition = codec.decodeFromString(serializer(), text)
    }
}

/** One-line summary such as `Low battery OR (No internet AND Every X minutes)`. [label] names a trigger type. */
fun Condition.describe(label: (typeId: String) -> String): String = describe(label, topLevel = true)

private fun Condition.describe(label: (String) -> String, topLevel: Boolean): String = when (this) {
    is Condition.Leaf -> label(trigger.typeId)
    is Condition.And -> children.join(" AND ", label, topLevel)
    is Condition.Or -> children.join(" OR ", label, topLevel)
}

private fun List<Condition>.join(separator: String, label: (String) -> String, topLevel: Boolean): String {
    val text = joinToString(separator) { it.describe(label, topLevel = false) }
    return if (size > 1 && !topLevel) "($text)" else text
}
