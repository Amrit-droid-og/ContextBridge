package com.contextbridge.capture

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Tunables for the capture loop. */
data class CaptureConfig(
    val pollMs: Long = 40,             // how often to check whether a scroll has settled
    val stablePolls: Int = 1,          // unchanged polls in a row that count as "settled"
    val maxSettleMs: Long = 1200,      // give up waiting for a scroll to settle after this
    val staleRetryMs: Long = 200,      // pause before re-reading a screen that has not updated yet
    val maxSkipScreens: Int = 20,      // max screens scrolled in one go past already-read text
    val skipDelayMs: Long = 30,        // pause between those quick scrolls
    val swipeFraction: Float = 0.45f,  // slow swipe: share of the list height moved per swipe
    val swipeMs: Long = 1000,          // slow swipe: duration of the drag
    val swipeHoldMs: Long = 250,       // slow swipe: finger held still at the end, so the list does not fling
    val maxScrolls: Int = 400,         // hard cap on scroll steps
    val maxItems: Int = 3000,          // hard cap on captured items
    val paceMs: Long = 0,              // extra pause after each scroll (standard speed only)
) {
    companion object {
        /** Pro: the fastest settings that still captured every message in testing. */
        val FAST = CaptureConfig()
        /** Free: same accuracy, paced a little slower. */
        val STANDARD = CaptureConfig(paceMs = 180, maxSkipScreens = 6)
    }
}

/** Live status shared between the service, the overlay and the UI ("Test capture" screen). */
object CaptureState {
    data class Status(
        val serviceConnected: Boolean = false,
        val overlayVisible: Boolean = false,
        val targetPackage: String? = null,
        val scrollableFound: Boolean? = null,
        val running: Boolean = false,
        val captured: Int = 0,
        val message: String = "Idle",
    )

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status

    fun update(f: (Status) -> Status) = _status.update(f)
}
