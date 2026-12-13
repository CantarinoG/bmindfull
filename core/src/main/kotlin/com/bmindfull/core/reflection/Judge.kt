package com.bmindfull.core.reflection

import com.bmindfull.core.rule.Rule

/** What the user produced in response to a block: typed text or a recorded voice clip. */
sealed interface Submission {
    data class Text(val text: String) : Submission

    class Audio(val data: ByteArray, val mimeType: String) : Submission
}

sealed interface Verdict {
    /** [transcript] is set when the reflection was spoken. */
    data class Accepted(val transcript: String? = null) : Verdict

    /** Not a legitimate reflection; [note] explains why and is shown to the user. */
    data class Rejected(val note: String, val transcript: String? = null) : Verdict

    /** Could not be judged right now (e.g. offline). The reflection is kept and checked later. */
    data object Unavailable : Verdict
}

/** Decides whether a reflection is legitimate. Implemented with Gemini in the app. */
fun interface ReflectionJudge {
    suspend fun judge(rule: Rule, submission: Submission): Verdict
}
