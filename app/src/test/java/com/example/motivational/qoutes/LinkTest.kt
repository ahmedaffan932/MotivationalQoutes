package com.example.motivational.qoutes

import android.app.Application
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.share.ShareLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Addresses that come from outside the app. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class LinkTest {
    @Test
    fun `only our own addresses lead to a quote`() {
        val known = QuoteIds.idOf("Great hopes make great men.")
        fun id(link: String) = ShareLinks.quoteIdFromLink(Uri.parse(link))
        val code = QuoteIds.encode(known)
        assertEquals(known, id(ShareLinks.forQuote(known, "whatsapp", host = "example.org")))
        assertEquals(known, id("https://example.org/q/${code.uppercase()}"))
        listOf(
            "https://example.org/", "https://example.org/q/", "https://example.org/q/short", "https://example.org/q/$code/more",
            "https://example.org/privacy", "http://example.org/q/$code", "https://example.org/x/$code",
            "https://example.org/q/%2e%2e%2f%2e%2e", "https://example.org/q/uuuuuuuu", "q:$code", "mailto:a@b.c"
        ).forEach { assertNull(it, id(it)) }
        fun channel(link: String) = ShareLinks.channelOf(Uri.parse(link))
        assertEquals("whatsapp", channel("https://example.org/q/$code?c=whatsapp"))
        listOf("?c=", "?c=A%20B", "?c=<script>", "", "?c=${"x".repeat(30)}").forEach { assertNull(it, channel("https://example.org/q/$code$it")) }
        assertNull(channel("mailto:a@b.c?c=x"))
    }
}
