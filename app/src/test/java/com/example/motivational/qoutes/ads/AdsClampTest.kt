package com.example.motivational.qoutes.ads

import org.junit.Assert.assertEquals
import org.junit.Test

/** Remote Config can switch a placement off, never make it riskier than the limits in code. */
class AdsClampTest {

    @Test
    fun switchesAreOnOrOff() {
        assertEquals("am", Ads.clampSwitch("am"))
        assertEquals("am", Ads.clampSwitch(" am_large_hctr "))
        assertEquals("", Ads.clampSwitch(""))
        assertEquals("", Ads.clampSwitch("off"))
    }

    @Test
    fun nativesAreAlwaysTheSmallLayoutWithTheAdBadge() {
        assertEquals("am_small_lctr", Ads.clampNative("am_large_hctr"))
        assertEquals("am_small_lctr", Ads.clampNative("am_hctr"))
        assertEquals("am_small_lctr", Ads.clampNative("am_small_lctr"))
        assertEquals("", Ads.clampNative(""))
        assertEquals("", Ads.clampNative("none"))
    }

    /** No native is drawn between quotes, so Remote Config can never insert blank filler pages. */
    @Test
    fun inBetweenPositionIsAlwaysOff() {
        for (value in listOf("", "abc", "0", "1", "-4", "2", "5", " 8 ", "100", "100000")) {
            assertEquals("Remote Config value '$value'", 0, Ads.clampInBetweenPosition(value))
        }
    }

    @Test
    fun inBetweenStartIsAtLeastTwo() {
        assertEquals(2, Ads.clampInBetweenStart(""))
        assertEquals(2, Ads.clampInBetweenStart("0"))
        assertEquals(2, Ads.clampInBetweenStart("-3"))
        assertEquals(4, Ads.clampInBetweenStart("4"))
        assertEquals(100, Ads.clampInBetweenStart("9999"))
    }
}
