package com.example.motivational.qoutes.utils

/**
 * Lets one tap through until [reset]. A second tap while the first one's screen (or the
 * interstitial shown before it) is still opening is ignored, so no screen opens twice and none
 * opens on top of an ad.
 */
class TapGuard {
    private var busy = false

    /** True for the first tap since [reset]; false for every tap after it. */
    fun tryEnter(): Boolean {
        if (busy) return false
        busy = true
        return true
    }

    /** Call when the screen is back in front (onResume). */
    fun reset() {
        busy = false
    }
}
