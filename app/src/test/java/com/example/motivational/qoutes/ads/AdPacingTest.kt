package com.example.motivational.qoutes.ads

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AdPacingTest {
    private var now = 1_000_000L

    @Before
    fun setUp() {
        AdPacing.reset()
        AdPacing.clock = { now }
    }

    @After
    fun tearDown() {
        AdPacing.reset()
    }

    /** One full-screen ad, shown and closed at once. */
    private fun showAndClose() {
        AdPacing.onFullScreenShown()
        AdPacing.onFullScreenClosed()
    }

    @Test
    fun onlyEveryThirdNaturalBreakMayCarryAnInterstitial() {
        val allowed = (1..9).map { AdPacing.onQualifyingAction() }
        assertEquals(
            listOf(false, false, true, false, false, true, false, false, true),
            allowed
        )
    }

    @Test
    fun atLeastSixtySecondsBetweenFullScreenAds() {
        showAndClose()
        now += AdPacing.MIN_GAP_MS - 1
        assertFalse(AdPacing.fullScreenAllowed())
        now += 1
        assertTrue(AdPacing.fullScreenAllowed())
    }

    @Test
    fun theGapCountsFromWhenTheAdWasClosed() {
        AdPacing.onFullScreenShown()
        now += 30_000L
        AdPacing.onFullScreenClosed()
        now += 59_000L
        assertFalse(AdPacing.fullScreenAllowed())
        now += 1_000L
        assertTrue(AdPacing.fullScreenAllowed())
    }

    @Test
    fun noSecondAdWhileOneIsShowing() {
        AdPacing.onFullScreenShown()
        now += 10 * AdPacing.MIN_GAP_MS
        assertFalse(AdPacing.fullScreenAllowed())
    }

    @Test
    fun atMostSixFullScreenAdsPerSession() {
        repeat(AdPacing.MAX_FULL_SCREEN_PER_SESSION) {
            assertTrue(AdPacing.fullScreenAllowed())
            assertTrue(AdPacing.sessionCapLeft())
            showAndClose()
            now += AdPacing.MIN_GAP_MS
        }
        assertFalse(AdPacing.fullScreenAllowed())
        assertFalse(AdPacing.sessionCapLeft())
    }

    @Test
    fun aBlockedThirdBreakWaitsForTheSixth() {
        showAndClose()
        assertFalse(AdPacing.onQualifyingAction())
        assertFalse(AdPacing.onQualifyingAction())
        // The 3rd break comes inside the 60 s gap.
        assertFalse(AdPacing.onQualifyingAction())
        now += AdPacing.MIN_GAP_MS
        assertFalse(AdPacing.onQualifyingAction())
        assertFalse(AdPacing.onQualifyingAction())
        assertTrue(AdPacing.onQualifyingAction())
    }
}
