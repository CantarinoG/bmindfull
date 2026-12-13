package com.bmindfull.core.rule

import com.bmindfull.core.trigger.TriggerSpec
import com.bmindfull.core.trigger.TriggerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ConditionTest {
    private fun leaf(id: String) = Condition.Leaf(id, TriggerSpec(id))
    private fun on(msg: String) = TriggerState.Active(msg)

    @Test
    fun leafReportsItsMessage() {
        val result = leaf("a").evaluate(mapOf("a" to on("A on")))
        assertEquals(Evaluation.Active(listOf(TriggerReason("a", "a", "A on"))), result)
    }

    @Test
    fun missingLeafIsInactive() {
        assertEquals(Evaluation.Inactive, leaf("a").evaluate(emptyMap()))
    }

    @Test
    fun andNeedsAllAndCollectsAllReasons() {
        val c = Condition.And(listOf(leaf("a"), leaf("b")))
        assertEquals(Evaluation.Inactive, c.evaluate(mapOf("a" to on("A"))))
        val active = c.evaluate(mapOf("a" to on("A"), "b" to on("B"))) as Evaluation.Active
        assertEquals(listOf("a", "b"), active.reasons.map { it.leafId })
    }

    @Test
    fun orReportsOnlyTheBranchesThatHold() {
        val c = Condition.Or(listOf(leaf("a"), leaf("b")))
        val active = c.evaluate(mapOf("b" to on("B"), "a" to TriggerState.Inactive)) as Evaluation.Active
        assertEquals(listOf("b"), active.reasons.map { it.leafId })
        assertEquals(Evaluation.Inactive, c.evaluate(emptyMap()))
    }

    @Test
    fun nestedTreesAndLeafCollection() {
        val c = Condition.And(listOf(leaf("a"), Condition.Or(listOf(leaf("b"), leaf("c")))))
        assertEquals(listOf("a", "b", "c"), c.leaves().map { it.id })
        val active = c.evaluate(mapOf("a" to on("A"), "c" to on("C"))) as Evaluation.Active
        assertEquals(listOf("a", "c"), active.reasons.map { it.leafId })
    }

    @Test
    fun emptyGroupsAreRejected() {
        assertFailsWith<IllegalArgumentException> { Condition.And(emptyList()) }
        assertFailsWith<IllegalArgumentException> { Condition.Or(emptyList()) }
    }
}

class ConditionJsonTest {
    @Test
    fun roundTripsNestedTree() {
        val tree = Condition.And(
            listOf(
                Condition.Leaf("a", TriggerSpec("battery", mapOf("below" to "15"))),
                Condition.Or(
                    listOf(
                        Condition.Leaf("b", TriggerSpec("net")),
                        Condition.Leaf("c", TriggerSpec("time", mapOf("everyMinutes" to "30"))),
                    ),
                ),
            ),
        )
        assertEquals(tree, Condition.fromJson(tree.toJson()))
    }
}

class ConditionDescribeTest {
    private fun leaf(id: String) = Condition.Leaf(id, TriggerSpec(id))
    private val name = { typeId: String -> typeId.uppercase() }

    @Test
    fun describesNestedGroupsWithParenthesesOnlyWhereNeeded() {
        assertEquals("A", leaf("a").describe(name))
        assertEquals("A", Condition.And(listOf(leaf("a"))).describe(name))
        assertEquals("A OR B", Condition.Or(listOf(leaf("a"), leaf("b"))).describe(name))
        assertEquals(
            "A AND (B OR C)",
            Condition.And(listOf(leaf("a"), Condition.Or(listOf(leaf("b"), leaf("c"))))).describe(name),
        )
    }
}
