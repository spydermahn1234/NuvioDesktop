package com.nuvio.app.features.home.components

import kotlinx.coroutines.flow.update

/**
 * Whether a poster's hover preview card is open. Basic's hero auto-play holds while one is: it fired its full-screen
 * trailer under a card that was opening (or playing its own trailer), which then stood down for it (Dec 7). A counter,
 * as one card can open while the last is still closing.
 */
internal object HomeHoverPreviewState {
    private val openCountFlow = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** How many cards are open; more than zero means one is. */
    val openCount: kotlinx.coroutines.flow.StateFlow<Int> = openCountFlow

    fun cardOpened() = openCountFlow.update { it + 1 }
    fun cardClosed() = openCountFlow.update { (it - 1).coerceAtLeast(0) }
}
