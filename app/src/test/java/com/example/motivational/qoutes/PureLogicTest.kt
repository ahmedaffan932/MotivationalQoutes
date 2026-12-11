package com.example.motivational.qoutes

import com.example.motivational.qoutes.data.DailyPicker
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.data.SearchQuery
import com.example.motivational.qoutes.reminders.ReminderTimes
import com.example.motivational.qoutes.share.ShareLinks
import com.example.motivational.qoutes.share.ShareTarget
import com.example.motivational.qoutes.share.ShareTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URLDecoder
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class PureLogicTest {

    // --- daily quotes ---------------------------------------------------------------------

    @Test
    fun `a day always has the same quotes and the next day has different ones`() {
        val today = DailyPicker.positions(20_000, 448, 17)
        assertEquals(6, today.size)
        assertEquals(today, DailyPicker.positions(20_000, 448, 17))
        assertTrue(today.intersect(DailyPicker.positions(20_001, 448, 17).toSet()).isEmpty())
    }

    @Test
    fun `every quote in the pool gets its turn and positions stay in range`() {
        val seen = (0L until 75).flatMap { DailyPicker.positions(it, 448, 99_999) }
        assertEquals((1..448).toSet(), seen.toSet())
    }

    @Test
    fun `small and empty pools are fine`() {
        assertEquals(emptyList<Int>(), DailyPicker.positions(1, 0, 0))
        assertEquals(listOf(1, 2), DailyPicker.positions(0, 2, 0))
    }

    // --- search ---------------------------------------------------------------------------

    @Test
    fun `search text never becomes an fts operator`() {
        assertEquals("love*", SearchQuery.toMatch("Love"))
        assertEquals("love* s* labour*", SearchQuery.toMatch(" Love's  labour "))
        assertEquals("not* or* near*", SearchQuery.toMatch("NOT \"OR\" NEAR"))
        assertNull(SearchQuery.toMatch("  *\"-() "))
        assertEquals("topics:love", SearchQuery.topic("love"))
    }

    // --- reminder times -------------------------------------------------------------------

    private val karachi = ZoneId.of("Asia/Karachi")
    private val newYork = ZoneId.of("America/New_York")

    @Test
    fun `next reminder is later today or tomorrow`() {
        val now = ZonedDateTime.of(2026, 11, 24, 7, 0, 0, 0, karachi)
        assertEquals(now.withHour(8), ReminderTimes.next(now, 8 * 60))
        assertEquals(now.plusDays(1).withHour(6), ReminderTimes.next(now, 6 * 60))
        assertEquals("the same minute means tomorrow", now.plusDays(1), ReminderTimes.next(now, 7 * 60))
    }

    @Test
    fun `reminder keeps its clock time across daylight saving`() {
        // Clocks go back on November 1, 2026 in New York, so that day is 25 hours long.
        val before = ZonedDateTime.of(2026, 10, 31, 9, 0, 0, 0, newYork)
        val next = ReminderTimes.next(before, 8 * 60)
        assertEquals(LocalTime.of(8, 0), next.toLocalTime())
        assertEquals(24 * 60L, java.time.Duration.between(before, next).toMinutes())
        // Clocks go forward on March 14, 2027: 2:30 does not exist and moves to 3:30.
        val gap = ReminderTimes.next(ZonedDateTime.of(2027, 3, 14, 1, 0, 0, 0, newYork), 150)
        assertEquals(LocalTime.of(3, 30), gap.toLocalTime())
    }

    @Test
    fun `a reminder far too late is skipped`() {
        assertTrue(ReminderTimes.isOnTime(LocalTime.of(8, 0), 480))
        assertTrue(ReminderTimes.isOnTime(LocalTime.of(10, 59), 480))
        assertFalse(ReminderTimes.isOnTime(LocalTime.of(21, 0), 480))
        assertTrue("around midnight", ReminderTimes.isOnTime(LocalTime.of(0, 30), 23 * 60 + 45))
        assertTrue("a minute early", ReminderTimes.isOnTime(LocalTime.of(7, 59), 480))
    }

    // --- links ----------------------------------------------------------------------------

    private val id = QuoteIds.idOf("Great hopes make great men.")

    @Test
    fun `a shared link brings back the same quote after install`() {
        val link = ShareLinks.forQuote(id, "whatsapp", host = "")
        assertTrue(link.startsWith("https://play.google.com/store/apps/details?id="))
        val referrer = URLDecoder.decode(link.substringAfter("&referrer="), "UTF-8")
        assertEquals(id, ShareLinks.quoteIdFromReferrer(referrer))
    }

    @Test
    fun `with a domain the link is short`() {
        assertEquals(
            "https://example.org/q/${QuoteIds.encode(id)}?c=telegram",
            ShareLinks.forQuote(id, "telegram", host = "example.org"),
        )
    }

    @Test
    fun `the privacy policy moves with the site`() {
        assertEquals("https://example.org/privacy", ShareLinks.privacyPage("example.org"))
        assertTrue(ShareLinks.privacyPage("").startsWith("https://sites.google.com/"))
    }

    @Test
    fun `other referrers are ignored`() {
        assertNull(ShareLinks.quoteIdFromReferrer("utm_source=google-play&utm_medium=organic"))
        assertNull(ShareLinks.quoteIdFromReferrer(""))
        assertNull(ShareLinks.quoteIdFromReferrer("utm_source=share&utm_content=q_not-a-code"))
        assertNull(ShareLinks.quoteIdFromReferrer("%%%&=&utm_source=share&utm_content=%zz"))
    }

    // --- share targets --------------------------------------------------------------------

    @Test
    fun `last used apps come first and the rest keep their order`() {
        val ordered = ShareTargets.order(ShareTargets.all, listOf("telegram", "x")).map { it.id }
        assertEquals(listOf("telegram", "x", "whatsapp"), ordered.take(3))
        assertEquals(ShareTargets.all.size, ordered.toSet().size)
    }

    @Test
    fun `stories are hidden until there is a Meta app id`() {
        val story = ShareTargets.all.first { it.kind == ShareTarget.Kind.INSTAGRAM_STORY }
        assertFalse(ShareTargets.usable(story, metaAppId = ""))
        assertTrue(ShareTargets.usable(story, metaAppId = "1234"))
        assertTrue(ShareTargets.usable(ShareTargets.all.first { it.id == "whatsapp" }, metaAppId = ""))
    }

    @Test
    fun `the manifest declares every app we look for`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        ShareTargets.all.forEach {
            assertTrue(it.packageName, manifest.contains("<package android:name=\"${it.packageName}\" />"))
        }
    }

    @Test
    fun `own words are shared with a link to the app, not to a quote nobody has`() {
        val link = ShareLinks.forQuote(-3, "whatsapp", host = "")
        assertTrue(link.startsWith(ShareLinks.storePage() + "&referrer="))
        assertTrue("utm_content%3Down" in link)
        assertNull(ShareLinks.quoteIdFromReferrer("utm_source=share&utm_medium=whatsapp&utm_content=own"))
        assertEquals("https://quotes.example/?c=x", ShareLinks.forQuote(-3, "x", host = "quotes.example"))
        assertEquals("own", QuoteIds.label(-3))
        assertEquals(QuoteIds.encode(3), QuoteIds.label(3))
    }
}
