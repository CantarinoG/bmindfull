package com.bmindfull.core.engine

import com.bmindfull.core.rule.Condition
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerRegistry
import com.bmindfull.core.trigger.TriggerSpec
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/** Plugin whose state per type is driven by the test. */
private class ControlledPlugin(override val typeId: String) : TriggerPlugin {
    override val displayName = typeId
    val state = MutableStateFlow<TriggerState>(TriggerState.Inactive)
    override fun observe(params: Map<String, String>): Flow<TriggerState> = state
    fun on() { state.value = TriggerState.Active("$typeId on") }
    fun off() { state.value = TriggerState.Inactive }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RuleEngineTest {
    private val battery = ControlledPlugin("battery")
    private val net = ControlledPlugin("net")
    private val registry = TriggerRegistry(listOf(battery, net))

    private fun leaf(id: String) = Condition.Leaf(id, TriggerSpec(id))

    @Test
    fun orFiringNamesTheTriggerThatCausedIt() = runTest {
        val rule = Rule("r", "r", Condition.Or(listOf(leaf("battery"), leaf("net"))))
        val engine = RuleEngine(registry) { currentTime }
        val fired = mutableListOf<Firing>()
        backgroundScope.launch { engine.firings(listOf(rule)).toList(fired) }
        runCurrent()
        assertEquals(0, fired.size)

        net.on(); runCurrent()
        assertEquals(1, fired.size)
        assertEquals(listOf("net"), fired[0].reasons.map { it.leafId })
    }

    @Test
    fun andFiresOnlyWhenAllHold() = runTest {
        val rule = Rule("r", "r", Condition.And(listOf(leaf("battery"), leaf("net"))))
        val engine = RuleEngine(registry) { currentTime }
        val fired = mutableListOf<Firing>()
        backgroundScope.launch { engine.firings(listOf(rule)).toList(fired) }

        battery.on(); runCurrent()
        assertEquals(0, fired.size)
        net.on(); runCurrent()
        assertEquals(1, fired.size)
    }

    @Test
    fun doesNotRefireWhilePendingAndHonoursCooldownAfterResolve() = runTest {
        val rule = Rule("r", "r", leaf("battery"), cooldown = 10.minutes)
        val engine = RuleEngine(registry) { currentTime }
        val fired = mutableListOf<Firing>()
        backgroundScope.launch { engine.firings(listOf(rule)).toList(fired) }

        battery.on(); runCurrent()
        assertEquals(1, fired.size)

        // Condition flaps while the block is still pending: no second firing.
        battery.off(); runCurrent(); battery.on(); runCurrent()
        assertEquals(1, fired.size)

        engine.resolve(rule)
        runCurrent()
        advanceTimeBy(9.minutes.inWholeMilliseconds); runCurrent()
        assertEquals(1, fired.size)
        advanceTimeBy(1.minutes.inWholeMilliseconds + 1); runCurrent()
        assertEquals(2, fired.size)
    }

    @Test
    fun cooldownIsDroppedIfConditionClearsMeanwhile() = runTest {
        val rule = Rule("r", "r", leaf("battery"), cooldown = 10.minutes)
        val engine = RuleEngine(registry) { currentTime }
        val fired = mutableListOf<Firing>()
        backgroundScope.launch { engine.firings(listOf(rule)).toList(fired) }

        battery.on(); runCurrent()
        engine.resolve(rule); runCurrent()
        battery.off(); runCurrent()
        advanceTimeBy(20.minutes.inWholeMilliseconds); runCurrent()
        assertEquals(1, fired.size)
    }

    @Test
    fun aBrokenRuleDoesNotStopTheOthers() = runTest {
        val broken = Rule("broken", "Broken", leaf("no-such-trigger"))
        val good = Rule("good", "Good", leaf("battery"))
        val errors = mutableListOf<String>()
        val engine = RuleEngine(registry, { rule, _ -> errors += rule.id }) { currentTime }
        val fired = mutableListOf<Firing>()
        backgroundScope.launch { engine.firings(listOf(broken, good)).toList(fired) }
        runCurrent()

        battery.on(); runCurrent()
        assertEquals(listOf("broken"), errors)
        assertEquals(listOf("good"), fired.map { it.rule.id })
    }

    @Test
    fun disabledRulesNeverFire() = runTest {
        val rule = Rule("r", "r", leaf("battery"), enabled = false)
        val engine = RuleEngine(registry) { currentTime }
        val fired = mutableListOf<Firing>()
        backgroundScope.launch { engine.firings(listOf(rule)).toList(fired) }
        battery.on(); runCurrent()
        assertEquals(0, fired.size)
    }
}
