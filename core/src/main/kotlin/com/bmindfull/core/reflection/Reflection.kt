package com.bmindfull.core.reflection

import com.bmindfull.core.rule.TriggerReason

enum class ReflectionStatus {
    /** The block is showing; the user has not submitted text yet. */
    Blocked,

    /** Text written but not yet judged (e.g. written offline). Re-checked when online. */
    PendingVerification,

    /** Closed without reflecting while test mode was on. Never blocks. */
    Dismissed,

    /** Judged legitimate. */
    Accepted,

    /** Judged not legitimate; the phone is blocked again. */
    Rejected,
}

/** One block episode and what the user wrote in response. */
data class Reflection(
    val id: Long = 0,
    val ruleId: String,
    val ruleName: String,
    /** The triggers that caused this block (shown on the overlay). */
    val reasons: List<TriggerReason>,
    /** Typed text, or the transcript of a voice reflection once Gemini has produced it. */
    val text: String? = null,
    /** True if the user answered by voice. */
    val viaVoice: Boolean = false,
    /** Recorded clip waiting to be judged (kept only until a final verdict). */
    val audioPath: String? = null,
    val status: ReflectionStatus = ReflectionStatus.Blocked,
    /** Verifier's explanation, shown when rejected. */
    val verdictNote: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long = createdAtMillis,
)
