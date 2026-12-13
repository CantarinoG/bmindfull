package com.bmindfull.app.system

import com.bmindfull.app.data.ReflectionRepository
import com.bmindfull.app.data.RuleRepository
import com.bmindfull.core.engine.Firing
import com.bmindfull.core.engine.RuleEngine
import com.bmindfull.core.reflection.Reflection
import kotlinx.coroutines.flow.collectLatest

/** Called when a rule fires. The overlay (block screen) plugs in here. */
fun interface FiringHandler {
    suspend fun onFiring(firing: Firing)
}

/** Records the block episode so it shows up in history and can be resolved later. */
class RecordingFiringHandler(private val reflections: ReflectionRepository) : FiringHandler {
    override suspend fun onFiring(firing: Firing) {
        reflections.add(
            Reflection(
                ruleId = firing.rule.id,
                ruleName = firing.rule.name,
                reasons = firing.reasons,
                createdAtMillis = firing.atMillis,
            ),
        )
    }
}

/** Runs the rule engine over the current rules, restarting whenever the rules change. */
class Monitor(
    private val rules: RuleRepository,
    private val engine: RuleEngine,
    private val handler: FiringHandler,
) {
    suspend fun run() {
        rules.observeAll().collectLatest { current ->
            engine.firings(current).collect { handler.onFiring(it) }
        }
    }
}
