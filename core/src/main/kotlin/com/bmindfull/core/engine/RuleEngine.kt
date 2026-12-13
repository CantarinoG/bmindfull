package com.bmindfull.core.engine

import com.bmindfull.core.rule.Evaluation
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.rule.TriggerReason
import com.bmindfull.core.trigger.TriggerRegistry
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update

fun interface TimeSource {
    fun nowMillis(): Long
}

/** A rule fired; [reasons] lists exactly which triggers caused it. */
data class Firing(val rule: Rule, val reasons: List<TriggerReason>, val atMillis: Long)

/**
 * Watches rules and emits a [Firing] when a rule's condition holds, it is not already
 * awaiting resolution, and its cooldown has elapsed.
 *
 * After a firing the rule stays "pending" (no further firings) until [resolve] is called,
 * which also starts the cooldown. If the condition still holds once the cooldown ends,
 * the rule fires again.
 */
class RuleEngine(
    private val registry: TriggerRegistry,
    /** Called when one rule fails (e.g. it references a trigger type that no longer exists). */
    private val onRuleError: (Rule, Throwable) -> Unit = { _, _ -> },
    private val time: TimeSource,
) {
    private data class Gate(val pending: Boolean = false, val cooldownUntilMillis: Long = 0)

    private val gates = MutableStateFlow<Map<String, Gate>>(emptyMap())

    fun firings(rules: List<Rule>): Flow<Firing> =
        rules.filter { it.enabled }.map { rule -> firings(rule).catch { onRuleError(rule, it) } }.merge()

    /** Call when the user has satisfied the block for [rule]; starts its cooldown. */
    fun resolve(rule: Rule) {
        val until = time.nowMillis() + rule.cooldown.inWholeMilliseconds
        gates.update { it + (rule.id to Gate(pending = false, cooldownUntilMillis = until)) }
    }

    private fun gate(ruleId: String): Flow<Gate> =
        gates.map { it[ruleId] ?: Gate() }.distinctUntilChanged()

    private fun evaluations(rule: Rule): Flow<Evaluation> {
        val leaves = rule.condition.leaves()
        val flows = leaves.map { leaf ->
            registry.require(leaf.trigger.typeId)
                .observe(leaf.trigger.params)
                .onStart { emit(TriggerState.Inactive) }
        }
        return combine(flows) { states ->
            rule.condition.evaluate(leaves.indices.associate { leaves[it].id to states[it] })
        }.distinctUntilChanged()
    }

    private fun firings(rule: Rule): Flow<Firing> = channelFlow {
        combine(evaluations(rule), gate(rule.id)) { e, g -> e to g }
            .collectLatest { (evaluation, gate) ->
                if (evaluation is Evaluation.Active && !gate.pending) {
                    val wait = gate.cooldownUntilMillis - time.nowMillis()
                    if (wait > 0) delay(wait)
                    send(Firing(rule, evaluation.reasons, time.nowMillis()))
                    gates.update { it + (rule.id to gate.copy(pending = true)) }
                }
            }
    }
}
