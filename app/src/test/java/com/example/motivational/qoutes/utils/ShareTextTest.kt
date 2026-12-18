package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ShareTextTest {
    @Test
    fun regularAndSeasonalLinksKeepTheEntireReferrerEncoded() {
        val prefix = "https://play.google.com/store/apps/details?id=com.example.quotes" +
            "&referrer=utm_source%3Dshare%26utm_medium%3Dapp%26utm_campaign%3D"
        for ((seasonal, campaign) in listOf(false to "quote", true to "ny2027")) {
            val link = ShareText.link("com.example.quotes", ShareText.campaign(seasonal))
            assertEquals(prefix + campaign, link)
            val referrer = link.substringAfter("&referrer=")
            assertFalse(referrer.contains(' '))
            assertFalse(referrer.contains('&'))
        }
    }
}
