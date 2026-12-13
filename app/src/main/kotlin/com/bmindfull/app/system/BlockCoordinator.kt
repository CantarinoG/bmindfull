package com.bmindfull.app.system

import com.bmindfull.app.data.ReflectionRepository
import com.bmindfull.app.data.RuleRepository
import com.bmindfull.core.engine.Firing
import com.bmindfull.core.engine.RuleEngine
import com.bmindfull.core.reflection.Reflection
import com.bmindfull.core.reflection.ReflectionJudge
import com.bmindfull.core.reflection.ReflectionStatus
import com.bmindfull.core.reflection.Verdict
import com.bmindfull.core.rule.Condition
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.rule.TriggerReason
import com.bmindfull.core.trigger.TriggerSpec
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the block screen shows. */
data class BlockUi(
    val reflectionId: Long,
    val ruleName: String,
    val reasons: List<TriggerReason>,
    val prompt: String,
    val minLength: Int,
    /** Why the last attempt was rejected, if it was. */
    val rejectionNote: String? = null,
)

/** The thing that actually covers the screen. */
interface BlockScreen {
    /** Called with the user's text; the screen suspends the submit button until it returns. */
    var onSubmit: suspend (String) -> Unit
    fun show(ui: BlockUi)
    fun hide()
}

/**
 * Turns rule firings into blocks, and reflections into unblocking.
 * One block is on screen at a time; further firings queue up behind it.
 */
class BlockCoordinator(
    private val rules: RuleRepository,
    private val reflections: ReflectionRepository,
    private val engine: RuleEngine,
    private val screen: BlockScreen,
    private val judge: ReflectionJudge,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : FiringHandler {
    private val lock = Mutex()
    private var active: Reflection? = null

    init {
        screen.onSubmit = ::submit
    }

    override suspend fun onFiring(firing: Firing) = lock.withLock {
        val existing = reflections.blocking().firstOrNull { it.ruleId == firing.rule.id }
        if (existing == null) {
            reflections.add(
                Reflection(
                    ruleId = firing.rule.id,
                    ruleName = firing.rule.name,
                    reasons = firing.reasons,
                    createdAtMillis = firing.atMillis,
                ),
            )
        }
        if (active == null) showNext()
    }

    /** Re-shows blocks that were on screen when the process died. */
    override suspend fun restore() = lock.withLock { if (active == null) showNext() }

    /**
     * Judges reflections that were written while the judge was unavailable. Legitimate ones are
     * settled; rejected ones block the phone again.
     */
    suspend fun recheckPending() = lock.withLock {
        for (pending in reflections.pendingVerification()) {
            val text = pending.text ?: continue
            val rule = ruleFor(pending.ruleId)
            val now = nowMillis()
            when (val verdict = judge.judge(rule, text)) {
                Verdict.Accepted ->
                    reflections.update(pending.copy(status = ReflectionStatus.Accepted, verdictNote = null, updatedAtMillis = now))
                is Verdict.Rejected ->
                    reflections.update(pending.copy(status = ReflectionStatus.Rejected, verdictNote = verdict.note, updatedAtMillis = now))
                Verdict.Unavailable -> return@withLock // Still can't judge; try again later.
            }
        }
        if (active == null) showNext()
    }

    /** Fires a fake rule so the block screen can be previewed. */
    suspend fun fireTest() = onFiring(
        Firing(
            TEST_RULE,
            listOf(TriggerReason("test", "test", "Manual test of the block screen")),
            nowMillis(),
        ),
    )

    suspend fun submit(text: String) = lock.withLock {
        val current = active ?: return@withLock
        val rule = ruleFor(current.ruleId)
        val trimmed = text.trim()
        if (trimmed.length < rule.minReflectionLength) return@withLock

        val now = nowMillis()
        when (val verdict = judge.judge(rule, trimmed)) {
            Verdict.Accepted -> {
                reflections.update(current.copy(text = trimmed, status = ReflectionStatus.Accepted, verdictNote = null, updatedAtMillis = now))
                finish(rule)
            }
            Verdict.Unavailable -> {
                reflections.update(current.copy(text = trimmed, status = ReflectionStatus.PendingVerification, updatedAtMillis = now))
                finish(rule)
            }
            is Verdict.Rejected -> {
                val rejected = current.copy(text = trimmed, status = ReflectionStatus.Rejected, verdictNote = verdict.note, updatedAtMillis = now)
                reflections.update(rejected)
                active = rejected
                screen.show(rejected.toUi(rule))
            }
        }
    }

    private suspend fun finish(rule: Rule) {
        engine.resolve(rule)
        active = null
        screen.hide()
        showNext()
    }

    private suspend fun showNext() {
        val next = reflections.blocking().firstOrNull() ?: return
        active = next
        screen.show(next.toUi(ruleFor(next.ruleId)))
    }

    private suspend fun ruleFor(id: String): Rule =
        if (id == TEST_RULE.id) TEST_RULE else rules.get(id) ?: Rule(id, id, Condition.Leaf("missing", TriggerSpec("missing")))

    private fun Reflection.toUi(rule: Rule) = BlockUi(
        reflectionId = id,
        ruleName = ruleName,
        reasons = reasons,
        prompt = rule.reflectionPrompt.ifBlank { DEFAULT_PROMPT },
        minLength = rule.minReflectionLength,
        rejectionNote = if (status == ReflectionStatus.Rejected) verdictNote else null,
    )

    companion object {
        const val DEFAULT_PROMPT = "Why did this happen, and what do you want to do next?"

        val TEST_RULE = Rule(
            id = "test",
            name = "Test block",
            condition = Condition.Leaf("test", TriggerSpec("test")),
            reflectionPrompt = "This is a preview of the block screen. Write a few sentences to continue.",
            minReflectionLength = 20,
        )
    }
}
