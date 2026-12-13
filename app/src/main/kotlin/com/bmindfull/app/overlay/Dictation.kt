package com.bmindfull.app.overlay

import kotlinx.coroutines.flow.MutableSharedFlow

/** Carries speech-recognition results from [DictationActivity] to the block overlay. */
object DictationBus {
    sealed interface Event {
        data object Listening : Event
        data class Partial(val text: String) : Event
        data class Final(val text: String) : Event
        data class Failed(val message: String) : Event
    }

    val events = MutableSharedFlow<Event>(extraBufferCapacity = 16)
    val stopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
}

/** Adds dictated words to what has already been typed. */
fun appendDictation(current: String, spoken: String): String {
    val addition = spoken.trim()
    if (addition.isEmpty()) return current
    return if (current.isBlank()) addition else current.trimEnd() + " " + addition
}
