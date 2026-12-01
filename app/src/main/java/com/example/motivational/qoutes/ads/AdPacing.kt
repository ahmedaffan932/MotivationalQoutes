package com.example.motivational.qoutes.ads

import android.os.SystemClock

/**
 * Frequency caps for full-screen ads, for one session (the app's process).
 *
 * - An interstitial may come only at a natural break (opening a category), and only on every
 *   [ACTIONS_PER_INTERSTITIAL]th one.
 * - At least [MIN_GAP_MS] between any two full-screen ads.
 * - At most [MAX_FULL_SCREEN_PER_SESSION] full-screen ads per session.
 * - Never on Back, exit, onResume or when returning to a screen: nothing calls these there.
 *
 * Remote Config cannot change these numbers.
 */
object AdPacing {
    const val ACTIONS_PER_INTERSTITIAL = 3
    const val MIN_GAP_MS = 60_000L
    const val MAX_FULL_SCREEN_PER_SESSION = 6

    private var qualifyingActions = 0
    private var fullScreenShown = 0
    private var lastFullScreenAt = 0L
    private var showing = false

    private fun now() = SystemClock.elapsedRealtime()

    /** Counts one natural break. True when this one may carry an interstitial. */
    fun onQualifyingAction(): Boolean {
        qualifyingActions++
        return qualifyingActions % ACTIONS_PER_INTERSTITIAL == 0 && fullScreenAllowed()
    }

    /** True when another full-screen ad would respect the gap and the session cap. */
    fun fullScreenAllowed(): Boolean {
        if (showing) return false
        if (fullScreenShown >= MAX_FULL_SCREEN_PER_SESSION) return false
        if (lastFullScreenAt != 0L && now() - lastFullScreenAt < MIN_GAP_MS) return false
        return true
    }

    /** True while the session cap still leaves room, so preloading one more is useful. */
    fun sessionCapLeft(): Boolean = fullScreenShown < MAX_FULL_SCREEN_PER_SESSION

    fun onFullScreenShown() {
        showing = true
        fullScreenShown++
        lastFullScreenAt = now()
    }

    fun onFullScreenClosed() {
        showing = false
        lastFullScreenAt = now()
    }
}
