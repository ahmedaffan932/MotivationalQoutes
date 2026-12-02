package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class QuoteNotificationTextTest {

    @Test
    fun title_capitalisesTheCategory() {
        assertEquals("Love", QuoteNotificationText.title("love", "Daily Quotes"))
        assertEquals("Life lessons", QuoteNotificationText.title("life lessons", "Daily Quotes"))
        assertEquals("A", QuoteNotificationText.title("a", "Daily Quotes"))
        assertEquals("Wisdom", QuoteNotificationText.title("Wisdom", "Daily Quotes"))
    }

    @Test
    fun title_fallsBackWhenTheCategoryIsMissing() {
        // "" is the case that crashed NotificationReceiver with StringIndexOutOfBoundsException.
        assertEquals("Daily Quotes", QuoteNotificationText.title("", "Daily Quotes"))
        assertEquals("Daily Quotes", QuoteNotificationText.title("   ", "Daily Quotes"))
        assertEquals("Daily Quotes", QuoteNotificationText.title(null, "Daily Quotes"))
    }

    @Test
    fun channelId_keepsTheCategory() {
        // Unchanged for real categories, so channels that users already have stay the same.
        assertEquals("love", QuoteNotificationText.channelId("love"))
        assertEquals("Life lessons", QuoteNotificationText.channelId("Life lessons"))
    }

    @Test
    fun channelId_isNeverEmpty() {
        assertEquals(QuoteNotificationText.FALLBACK_CHANNEL_ID, QuoteNotificationText.channelId(""))
        assertEquals(QuoteNotificationText.FALLBACK_CHANNEL_ID, QuoteNotificationText.channelId("  "))
        assertEquals(QuoteNotificationText.FALLBACK_CHANNEL_ID, QuoteNotificationText.channelId(null))
    }
}
