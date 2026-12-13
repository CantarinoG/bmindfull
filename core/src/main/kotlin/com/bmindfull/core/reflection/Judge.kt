package com.bmindfull.core.reflection

import com.bmindfull.core.rule.Rule

sealed interface Verdict {
    data object Accepted : Verdict

    /** Not a legitimate reflection; [note] explains why and is shown to the user. */
    data class Rejected(val note: String) : Verdict

    /** Could not be judged right now (e.g. offline). The text is kept and checked later. */
    data object Unavailable : Verdict
}

/** Decides whether a written reflection is legitimate. Implemented with Gemini in the app. */
fun interface ReflectionJudge {
    suspend fun judge(rule: Rule, text: String): Verdict
}
