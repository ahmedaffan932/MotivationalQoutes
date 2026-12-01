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

    @Test
    fun inBetweenPositionIsOffOrAtLeastFive() {
        assertEquals(0, Ads.clampInBetweenPosition(""))
        assertEquals(0, Ads.clampInBetweenPosition("abc"))
        assertEquals(0, Ads.clampInBetweenPosition("0"))
        assertEquals(0, Ads.clampInBetweenPosition("1"))
        assertEquals(0, Ads.clampInBetweenPosition("-4"))
        assertEquals(5, Ads.clampInBetweenPosition("2"))
        assertEquals(5, Ads.clampInBetweenPosition("5"))
        assertEquals(8, Ads.clampInBetweenPosition(" 8 "))
        assertEquals(100, Ads.clampInBetweenPosition("100000"))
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
