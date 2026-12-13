package com.bmindfull.app.overlay

import kotlinx.coroutines.flow.MutableSharedFlow

/** Carries recording progress from [RecordingActivity] to the block overlay. */
object RecordingBus {
    sealed interface Event {
        data class Started(val atMillis: Long) : Event
        data class Finished(val path: String, val durationMillis: Long) : Event
        data class Failed(val message: String) : Event
    }

    val events = MutableSharedFlow<Event>(extraBufferCapacity = 16)
    val stopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
}

/** m:ss for a duration in milliseconds. */
fun formatDuration(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
