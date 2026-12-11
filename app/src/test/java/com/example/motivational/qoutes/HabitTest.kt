package com.example.motivational.qoutes

import com.example.motivational.qoutes.data.DayLog
import com.example.motivational.qoutes.data.FeedRow
import com.example.motivational.qoutes.data.HomeFeed
import com.example.motivational.qoutes.data.Streak
import com.example.motivational.qoutes.data.Topics
import com.example.motivational.qoutes.data.Week
import com.example.motivational.qoutes.data.WeekTheme
import com.example.motivational.qoutes.utils.ReviewPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class HabitTest {

    // --- streak -------------------------------------------------------------------------------

    private fun streak(vararg days: Long, today: Long = 100) = Streak.of(days.toList(), today)

    @Test
    fun `nothing read yet is no streak`() = assertEquals(Streak(0, 0, false), streak())

    @Test
    fun `the first day is a streak of one`() = assertEquals(Streak(1, 1, true), streak(100))

    @Test
    fun `days in a row add up`() = assertEquals(Streak(4, 4, true), streak(97, 98, 99, 100))

    @Test
    fun `a streak is kept until the end of the next day`() =
        assertEquals(Streak(3, 3, false), streak(97, 98, 99))

    @Test
    fun `missing a whole day ends it but the longest stays`() {
        assertEquals(Streak(0, 3, false), streak(96, 97, 98))
        assertEquals(Streak(1, 3, true), streak(96, 97, 98, 100))
    }

    @Test
    fun `a clock that was set ahead does not count`() =
        assertEquals(Streak(1, 1, true), streak(100, 101, 102, 400))

    @Test
    fun `order does not matter`() = assertEquals(Streak(3, 3, true), streak(100, 98, 99))

    // --- week ---------------------------------------------------------------------------------

    @Test
    fun `a week runs from Monday to Sunday`() {
        val monday = LocalDate.of(2026, 11, 23)
        assertEquals(DayOfWeek.MONDAY, monday.dayOfWeek)
        for (i in 0L..6L) assertEquals(monday, Week.startOf(monday.plusDays(i)))
        assertEquals(monday.plusDays(7), Week.startOf(monday.plusDays(7)))
    }

    @Test
    fun `a week adds up and knows when there is too little to share`() {
        val monday = LocalDate.of(2026, 11, 23)
        fun week(vararg logs: DayLog) =
            Week(monday, monday.plusDays(6), logs.associateBy { LocalDate.ofEpochDay(it.day) }, Streak.NONE)

        val first = monday.toEpochDay()
        val full = week(DayLog(first, 4, 1, 2), DayLog(first + 1, 0, 0, 1), DayLog(first + 2, 3, 2, 0))
        assertEquals(listOf(2, 7, 3, 3), listOf(full.daysRead, full.read, full.saved, full.shared))
        assertTrue(full.worthSharing)
        assertFalse(week(DayLog(first, 30)).worthSharing)
        assertFalse(week(DayLog(first, 2), DayLog(first + 1, 2)).worthSharing)
        assertFalse(week().worthSharing)
    }

    // --- home feed ----------------------------------------------------------------------------

    private fun rows(from: Long, count: Int, author: (Int) -> String = { "Author $it" }, daily: (Int) -> Int = { 0 }) =
        (0 until count).map { FeedRow(from + it, author(it), daily(it)) }

    private fun order(
        topics: List<List<FeedRow>>,
        seen: Map<Long, Long> = emptyMap(),
        held: Set<Int> = emptySet(),
        seed: Int = 1,
        others: List<List<FeedRow>> = emptyList(),
    ) = HomeFeed.order(topics, others, seen, held, Random(seed))

    @Test
    fun `a small topic is followed by new quotes from others before anything repeats`() {
        val ids = order(listOf(rows(1, 10)), seen = mapOf(1L to 9L, 2L to 8L), others = listOf(rows(5, 20)))
        assertEquals((3L..10L).toSet(), ids.take(8).toSet())
        assertEquals((11L..24L).toSet(), ids.drop(8).take(14).toSet())
        assertEquals(listOf(2L, 1L), ids.takeLast(2))
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `every quote appears exactly once`() {
        val shared = rows(1, 50)
        val ids = order(listOf(shared, shared.take(20) + rows(100, 30)))
        assertEquals(80, ids.size)
        assertEquals(80, ids.toSet().size)
    }

    @Test
    fun `quotes that were seen come last, the oldest first`() {
        val ids = order(listOf(rows(1, 10)), seen = mapOf(3L to 50L, 5L to 20L, 7L to 90L))
        assertEquals(listOf(5L, 3L, 7L), ids.takeLast(3))
        assertTrue(ids.take(7).none { it in setOf(3L, 5L, 7L) })
    }

    @Test
    fun `when everything was seen the feed still has something`() {
        val ids = order(listOf(rows(1, 5)), seen = (1L..5L).associateWith { 100 - it })
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), ids)
    }

    @Test
    fun `the coming days keep their quotes`() {
        val ids = order(listOf(rows(1, 10, daily = { it + 1 })), held = setOf(1, 2, 3))
        assertEquals((4L..10L).toSet(), ids.toSet())
    }

    @Test
    fun `topics take turns`() {
        val ids = order(listOf(0L, 1000L, 2000L).map { from -> rows(from, 40, author = { "Author $from $it" }) })
        for (three in ids.take(90).chunked(3)) assertEquals(setOf(0L, 1L, 2L), three.map { it / 1000 }.toSet())
    }

    @Test
    fun `the best quotes stay near the front`() {
        val ids = order(listOf(rows(0, 300)))
        assertTrue(ids.take(30).all { it < 30 })
        assertNotEquals("shuffled a little", (0L until 30L).toList(), ids.take(30))
    }

    @Test
    fun `one day keeps its order and the next day has another`() {
        assertEquals(order(listOf(rows(0, 100)), seed = 3), order(listOf(rows(0, 100)), seed = 3))
        assertNotEquals(order(listOf(rows(0, 100)), seed = 3), order(listOf(rows(0, 100)), seed = 4))
    }

    @Test
    fun `the same author does not come twice in a row`() {
        val list = rows(0, 60, author = { if (it % 3 == 0) "Same" else "Author $it" })
        val byId = list.associateBy { it.id }
        val authors = order(listOf(list)).map { byId.getValue(it).author }
        val repeats = authors.zipWithNext().count { (a, b) -> a == b }
        assertTrue("$repeats repeats", repeats <= 1)
    }

    @Test
    fun `no topics is an empty feed, not a crash`() = assertEquals(emptyList<Long>(), order(emptyList()))

    @Test
    fun `the default topics exist`() = HomeFeed.DEFAULT_TOPICS.forEach { assertNotNull(it, Topics.find(it)) }

    // --- theme of the week --------------------------------------------------------------------

    @Test
    fun `a theme lasts from Monday to Sunday and exists`() {
        var date = LocalDate.of(2026, 1, 1)
        repeat(800) {
            val slug = WeekTheme.slugFor(date)
            assertNotNull(slug, Topics.find(slug))
            assertEquals(WeekTheme.slugFor(Week.startOf(date)), slug)
            date = date.plusDays(1)
        }
    }

    @Test
    fun `days people look for words for set the theme`() {
        assertEquals("change", WeekTheme.slugFor(LocalDate.of(2027, 1, 1)))
        assertEquals("love", WeekTheme.slugFor(LocalDate.of(2027, 2, 14)))
        assertEquals("family", WeekTheme.slugFor(LocalDate.of(2027, 5, 9)))
        assertEquals("gratitude", WeekTheme.slugFor(LocalDate.of(2026, 11, 26)))
        assertEquals("the whole week", "gratitude", WeekTheme.slugFor(LocalDate.of(2026, 11, 23)))
    }

    // --- rating request -----------------------------------------------------------------------

    @Test
    fun `the rating request waits for three shares or five days, and rests afterwards`() {
        val now = TimeUnit.DAYS.toMillis(20_000)
        fun due(shares: Int, streak: Int, daysAgo: Long?) = ReviewPrompt.isDue(
            shares, streak, daysAgo?.let { now - TimeUnit.DAYS.toMillis(it) } ?: 0L, now
        )
        assertFalse(due(2, 4, null))
        assertTrue(due(3, 0, null))
        assertTrue(due(0, 5, null))
        assertFalse(due(9, 9, 119))
        assertTrue(due(9, 9, 120))
    }
}
