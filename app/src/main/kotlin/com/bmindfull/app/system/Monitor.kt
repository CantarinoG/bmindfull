package com.bmindfull.app.system

import com.bmindfull.app.data.RuleRepository
import com.bmindfull.core.engine.Firing
import com.bmindfull.core.engine.RuleEngine
import kotlinx.coroutines.flow.collectLatest

/** Called when a rule fires. The overlay (block screen) plugs in here. */
interface FiringHandler {
    suspend fun onFiring(firing: Firing)

    /** Called once when the monitor starts, to bring back state that survived a restart. */
    suspend fun restore() {}
}

/** Runs the rule engine over the current rules, restarting whenever the rules change. */
class Monitor(
    private val rules: RuleRepository,
    private val engine: RuleEngine,
    private val handler: FiringHandler,
) {
    suspend fun run() {
        handler.restore()
        rules.observeAll().collectLatest { current ->
            engine.firings(current).collect { handler.onFiring(it) }
        }
    }
}
