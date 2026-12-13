package com.bmindfull.core.rule

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

data class Rule(
    val id: String,
    val name: String,
    val condition: Condition,
    /** Quiet period after a reflection is accepted, before the rule may fire again. */
    val cooldown: Duration = 0.minutes,
    /** What the user should reflect about when this rule fires. */
    val reflectionPrompt: String = "",
    /** Instructions for the AI judging this rule's reflections. Blank uses the app-wide default. */
    val verificationPrompt: String = "",
    val minReflectionLength: Int = 0,
    val enabled: Boolean = true,
) {
    init {
        val ids = condition.leaves().map { it.id }
        require(ids.size == ids.toSet().size) { "Leaf ids must be unique within a rule" }
        require(minReflectionLength >= 0) { "minReflectionLength must not be negative" }
    }
}
