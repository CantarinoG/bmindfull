package com.bmindfull.app.system

import com.bmindfull.app.data.ReflectionRepository
import com.bmindfull.app.data.RuleRepository
import com.bmindfull.core.engine.Firing
import com.bmindfull.core.engine.RuleEngine
import com.bmindfull.core.reflection.Reflection
import com.bmindfull.core.reflection.ReflectionJudge
import com.bmindfull.core.reflection.ReflectionStatus
import com.bmindfull.core.reflection.Submission
import com.bmindfull.core.reflection.Verdict
import com.bmindfull.core.rule.Condition
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.rule.TriggerReason
import com.bmindfull.core.trigger.TriggerSpec
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the user handed in on the block screen. */
sealed interface UserReflection {
    data class Text(val text: String) : UserReflection

    /** A recorded clip on disk. */
    data class Voice(val path: String) : UserReflection
}

/** What the block screen shows. */
data class BlockUi(
    val reflectionId: Long,
    val ruleName: String,
    val reasons: List<TriggerReason>,
    val prompt: String,
    val minLength: Int,
    /** Why the last attempt was rejected, if it was. */
    val rejectionNote: String? = null,
    /** Changes after every judged attempt, so the screen can reset per-attempt state. */
    val version: Long = 0,
    /** A preview started from the app: it can be closed without reflecting. */
    val preview: Boolean = false,
    /** The block is real (a rule fired) but test mode lets it be closed. */
    val testMode: Boolean = false,
)

/** The thing that actually covers the screen. */
interface BlockScreen {
    /** Called with what the user submitted; the screen keeps the submit button busy until it returns. */
    var onSubmit: suspend (UserReflection) -> Unit
    /** Called when the user closes a preview block. */
    var onExitPreview: suspend () -> Unit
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
    private val audio: AudioFiles,
    /** Whether test mode is on: every block can then be closed without reflecting. */
    private val isTestMode: suspend () -> Boolean = { false },
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : FiringHandler {
    private val lock = Mutex()
    private var active: Reflection? = null

    init {
        screen.onSubmit = ::submit
        screen.onExitPreview = ::exitPreview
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
            val rule = ruleFor(pending.ruleId)
            val submission = submissionFor(pending)
            if (submission == null) {
                reflections.update(
                    pending.copy(
                        status = ReflectionStatus.Rejected,
                        verdictNote = "The recording was lost. Please reflect again.",
                        audioPath = null,
                        updatedAtMillis = nowMillis(),
                    ),
                )
                continue
            }
            val updated = judgeReflection(pending, rule, submission)
            if (updated.status == ReflectionStatus.PendingVerification) return@withLock // Still can't judge.
            reflections.update(updated)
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

    /**
     * Closes a block without reflecting. Allowed for the app's own preview and, in test mode, for
     * real rules: those are kept in the history as "Dismissed" so you can see they fired, and the
     * rule is resolved so its cooldown works as usual.
     */
    suspend fun exitPreview() = lock.withLock {
        val current = active ?: return@withLock
        val isPreview = current.ruleId == TEST_RULE.id
        if (!isPreview && !isTestMode()) return@withLock
        current.audioPath?.let(audio::delete)
        if (isPreview) {
            reflections.delete(current.id)
        } else {
            reflections.update(current.copy(status = ReflectionStatus.Dismissed, audioPath = null, updatedAtMillis = nowMillis()))
            engine.resolve(ruleFor(current.ruleId))
        }
        active = null
        screen.hide()
        showNext()
    }

    suspend fun submit(input: UserReflection) = lock.withLock {
        val current = active ?: return@withLock
        val rule = ruleFor(current.ruleId)
        val (base, submission) = when (input) {
            is UserReflection.Text -> {
                val trimmed = input.text.trim()
                if (trimmed.length < rule.minReflectionLength) return@withLock
                current to Submission.Text(trimmed)
            }
            is UserReflection.Voice -> {
                val bytes = audio.read(input.path) ?: return@withLock
                current.copy(audioPath = input.path) to Submission.Audio(bytes, AUDIO_MIME_TYPE)
            }
        }

        val updated = judgeReflection(base, rule, submission)
        reflections.update(updated)
        if (updated.status == ReflectionStatus.Rejected) {
            active = updated
            screen.show(updated.toUi(rule, testMode = isTestMode()))
        } else {
            finish(rule)
        }
    }

    private fun submissionFor(reflection: Reflection): Submission? = when {
        reflection.audioPath != null -> audio.read(reflection.audioPath!!)?.let { Submission.Audio(it, AUDIO_MIME_TYPE) }
        reflection.text != null -> Submission.Text(reflection.text!!)
        else -> null
    }

    /** Asks the judge and returns the reflection as it should now be stored. */
    private suspend fun judgeReflection(base: Reflection, rule: Rule, submission: Submission): Reflection {
        val now = nowMillis()
        val typed = (submission as? Submission.Text)?.text
        val voice = submission is Submission.Audio
        val updated = when (val verdict = judge.judge(rule, submission)) {
            is Verdict.Accepted -> {
                val text = typed ?: verdict.transcript
                val spoken = text?.trim()?.length ?: 0
                if (voice && spoken < rule.minReflectionLength) {
                    base.copy(
                        text = text, viaVoice = true, status = ReflectionStatus.Rejected, updatedAtMillis = now,
                        verdictNote = "Your recording was too short: ${rule.minReflectionLength} characters are needed, I heard $spoken.",
                    )
                } else {
                    base.copy(text = text, viaVoice = voice, status = ReflectionStatus.Accepted, verdictNote = null, updatedAtMillis = now)
                }
            }
            is Verdict.Rejected ->
                base.copy(text = typed ?: verdict.transcript, viaVoice = voice, status = ReflectionStatus.Rejected, verdictNote = verdict.note, updatedAtMillis = now)
            Verdict.Unavailable ->
                base.copy(text = typed ?: base.text, viaVoice = voice, status = ReflectionStatus.PendingVerification, updatedAtMillis = now)
        }
        // The clip is only kept while it still needs to be judged.
        if (updated.status == ReflectionStatus.PendingVerification) return updated
        updated.audioPath?.let(audio::delete)
        return updated.copy(audioPath = null)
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
        screen.show(next.toUi(ruleFor(next.ruleId), testMode = isTestMode()))
    }

    private suspend fun ruleFor(id: String): Rule =
        if (id == TEST_RULE.id) TEST_RULE else rules.get(id) ?: Rule(id, id, Condition.Leaf("missing", TriggerSpec("missing")))

    private fun Reflection.toUi(rule: Rule, testMode: Boolean) = BlockUi(
        reflectionId = id,
        ruleName = ruleName,
        reasons = reasons,
        prompt = rule.reflectionPrompt.ifBlank { DEFAULT_PROMPT },
        minLength = rule.minReflectionLength,
        rejectionNote = if (status == ReflectionStatus.Rejected) verdictNote else null,
        version = updatedAtMillis,
        preview = ruleId == TEST_RULE.id || testMode,
        testMode = testMode && ruleId != TEST_RULE.id,
    )

    companion object {
        const val AUDIO_MIME_TYPE = "audio/aac"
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
