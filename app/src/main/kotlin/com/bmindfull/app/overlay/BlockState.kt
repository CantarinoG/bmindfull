package com.bmindfull.app.overlay

import kotlinx.coroutines.flow.MutableStateFlow

/** Whether the full-screen block is on screen right now (not collapsed to the pill). */
object BlockState {
    val fullBlockShowing = MutableStateFlow(false)
}
