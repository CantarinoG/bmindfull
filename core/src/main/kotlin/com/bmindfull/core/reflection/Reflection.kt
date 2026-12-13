package com.bmindfull.core.reflection

import com.bmindfull.core.rule.TriggerReason

enum class ReflectionStatus {
    /** The block is showing; the user has not submitted text yet. */
    Blocked,

    /** Text written but not yet judged (e.g. written offline). Re-checked when online. */
    PendingVerification,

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
    val text: String? = null,
    val status: ReflectionStatus = ReflectionStatus.Blocked,
    /** Verifier's explanation, shown when rejected. */
    val verdictNote: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long = createdAtMillis,
)
