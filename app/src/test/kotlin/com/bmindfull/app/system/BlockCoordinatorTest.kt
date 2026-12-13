package com.bmindfull.app.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bmindfull.app.data.AppDatabase
import com.bmindfull.app.data.ReflectionRepository
import com.bmindfull.app.data.RuleRepository
import com.bmindfull.core.engine.Firing
import com.bmindfull.core.engine.RuleEngine
import com.bmindfull.core.reflection.ReflectionJudge
import com.bmindfull.core.reflection.ReflectionStatus
import com.bmindfull.core.reflection.Verdict
import com.bmindfull.core.rule.Condition
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.rule.TriggerReason
import com.bmindfull.core.trigger.TriggerRegistry
import com.bmindfull.core.trigger.TriggerSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class FakeScreen : BlockScreen {
    override var onSubmit: suspend (String) -> Unit = {}
    var shown: BlockUi? = null
    fun clear() { shown = null }
    override fun show(ui: BlockUi) { shown = ui }
    override fun hide() { shown = null }
}

@RunWith(RobolectricTestRunner::class)
class BlockCoordinatorTest {
    private lateinit var db: AppDatabase
    private lateinit var reflections: ReflectionRepository
    private lateinit var rules: RuleRepository
    private val screen = FakeScreen()
    private var verdict: Verdict = Verdict.Accepted
    private var judged = 0
    private lateinit var coordinator: BlockCoordinator

    private val ruleA = Rule("a", "Rule A", Condition.Leaf("l", TriggerSpec("x")), reflectionPrompt = "Why A?", minReflectionLength = 10)
    private val ruleB = Rule("b", "Rule B", Condition.Leaf("l", TriggerSpec("x")), minReflectionLength = 0)

    private fun firing(rule: Rule) = Firing(rule, listOf(TriggerReason("l", "x", "${rule.id} fired")), 1_000)

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        reflections = ReflectionRepository(db.reflectionDao())
        rules = RuleRepository(db.ruleDao())
        rules.save(ruleA)
        rules.save(ruleB)
        coordinator = BlockCoordinator(
            rules, reflections, RuleEngine(TriggerRegistry(emptyList())) { 0 }, screen,
            ReflectionJudge { _, _ -> judged++; verdict },
        ) { 5_000 }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun firingShowsTheBlockWithReasonsAndPrompt() = runBlocking {
        coordinator.onFiring(firing(ruleA))
        val ui = screen.shown!!
        assertEquals("Rule A", ui.ruleName)
        assertEquals("a fired", ui.reasons.single().message)
        assertEquals("Why A?", ui.prompt)
    }

    @Test
    fun ruleWithoutAPromptGetsTheDefault() = runBlocking {
        coordinator.onFiring(firing(ruleB))
        assertEquals(BlockCoordinator.DEFAULT_PROMPT, screen.shown?.prompt)
    }

    @Test
    fun acceptedReflectionUnblocks() = runBlocking {
        coordinator.onFiring(firing(ruleA))
        coordinator.submit("  a thoughtful answer  ")
        assertNull(screen.shown)
        val saved = reflections.observeAllOnce().single()
        assertEquals(ReflectionStatus.Accepted, saved.status)
        assertEquals("a thoughtful answer", saved.text)
    }

    @Test
    fun tooShortTextIsNotEvenJudged() = runBlocking {
        coordinator.onFiring(firing(ruleA))
        coordinator.submit("short")
        assertEquals(0, judged)
        assertEquals("Rule A", screen.shown?.ruleName)
    }

    @Test
    fun rejectedReflectionStaysBlockedWithTheNote() = runBlocking {
        verdict = Verdict.Rejected("Too vague")
        coordinator.onFiring(firing(ruleA))
        coordinator.submit("not really thinking here")
        assertEquals("Too vague", screen.shown?.rejectionNote)
        assertEquals(ReflectionStatus.Rejected, reflections.observeAllOnce().single().status)
    }

    @Test
    fun unavailableJudgeUnblocksAndQueuesTheTextForLater() = runBlocking {
        verdict = Verdict.Unavailable
        coordinator.onFiring(firing(ruleA))
        coordinator.submit("written while offline")
        assertNull(screen.shown)
        val pending = reflections.pendingVerification().single()
        assertEquals("written while offline", pending.text)
    }

    @Test
    fun repeatedFiringReusesTheOpenBlockAndSecondRuleQueues() = runBlocking {
        coordinator.onFiring(firing(ruleA))
        coordinator.onFiring(firing(ruleA))
        coordinator.onFiring(firing(ruleB))
        assertEquals(2, reflections.observeAllOnce().size)
        assertEquals("Rule A", screen.shown?.ruleName)

        coordinator.submit("a".repeat(10))
        assertEquals("Rule B", screen.shown?.ruleName)
    }

    @Test
    fun offlineReflectionLegitWhenCheckedLaterStaysAccepted() = runBlocking {
        verdict = Verdict.Unavailable
        coordinator.onFiring(firing(ruleA))
        coordinator.submit("written while offline")

        verdict = Verdict.Accepted
        coordinator.recheckPending()
        assertNull(screen.shown)
        assertEquals(ReflectionStatus.Accepted, reflections.observeAllOnce().single().status)
    }

    @Test
    fun offlineReflectionRejectedWhenCheckedLaterBlocksAgain() = runBlocking {
        verdict = Verdict.Unavailable
        coordinator.onFiring(firing(ruleA))
        coordinator.submit("written while offline")
        assertNull(screen.shown)

        verdict = Verdict.Rejected("Not genuine")
        coordinator.recheckPending()
        assertEquals("Not genuine", screen.shown?.rejectionNote)
        assertEquals(ReflectionStatus.Rejected, reflections.observeAllOnce().single().status)
    }

    @Test
    fun stillUnavailableKeepsThePendingReflection() = runBlocking {
        verdict = Verdict.Unavailable
        coordinator.onFiring(firing(ruleA))
        coordinator.submit("written while offline")
        coordinator.recheckPending()
        assertEquals(1, reflections.pendingVerification().size)
        assertNull(screen.shown)
    }

    @Test
    fun restoreReshowsABlockLeftOverFromBeforeARestart() = runBlocking {
        coordinator.onFiring(firing(ruleA))
        screen.clear()
        val fresh = BlockCoordinator(
            rules, reflections, RuleEngine(TriggerRegistry(emptyList())) { 0 }, screen, ReflectionJudge { _, _ -> verdict },
        )
        fresh.restore()
        assertEquals("Rule A", screen.shown?.ruleName)
    }

    @Test
    fun testBlockCanBeFiredAndCompleted() = runBlocking {
        coordinator.fireTest()
        assertEquals("Test block", screen.shown?.ruleName)
        coordinator.submit("x".repeat(20))
        assertNull(screen.shown)
    }
}

private suspend fun ReflectionRepository.observeAllOnce() = observeAll().first()
