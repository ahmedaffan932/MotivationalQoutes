package com.example.motivational.qoutes.utils

import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.database.BACKGROUND_COUNT
import com.example.motivational.qoutes.database.GROUPS
import com.example.motivational.qoutes.database.QuotModel
import com.example.motivational.qoutes.database.SEASON_CATEGORY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeasonTest {
    private val wish = QuotModel(-1, "", SEASON_CATEGORY, 1.0, "Happy New Year!", listOf("family"), wall = 15)

    @Test
    fun filterKeepsOrderAndMatchesWholeTags() {
        val friend = wish.copy(id = -2, Tags = listOf("friends"))
        val otherFamily = wish.copy(id = -3)
        val rows = listOf(wish, friend, otherFamily)
        assertEquals(rows, Season.filter(rows, null))
        assertEquals(listOf(wish, otherFamily), Season.filter(rows, "family"))
        assertTrue(Season.filter(rows, "friend").isEmpty())
    }

    @Test
    fun allPrecedesTheSeedGroupsInOrder() {
        assertEquals(listOf(null) + GROUPS, Season.groups.map { it.tag })
    }

    @Test
    fun backgroundsWrapAtBothEnds() {
        assertEquals(BACKGROUND_COUNT, Season.backgrounds.size)
        assertEquals(R.drawable.ny_bg_16, Season.background(-1))
        assertEquals(R.drawable.ny_bg_01, Season.background(0))
        assertEquals(R.drawable.ny_bg_16, Season.background(15))
        assertEquals(R.drawable.ny_bg_01, Season.background(16))
        assertEquals(0, Season.nextBackground(15))
    }

    @Test
    fun cardTextIncludesOnlyNonblankAuthors() {
        assertEquals(wish.Quote, Season.cardText(wish))
        assertEquals(wish.Quote, Season.cardText(wish.copy(Author = "  ")))
        assertEquals("Happy New Year!\n\n— Jo", Season.cardText(wish.copy(Author = "Jo")))
    }

    @Test
    fun seasonIncludesBothBoundaryDates() {
        assertFalse(Season.isOn(LocalDate.of(2026, 11, 30)))
        assertTrue(Season.isOn(LocalDate.of(2026, 12, 1)))
        assertTrue(Season.isOn(LocalDate.of(2027, 1, 15)))
        assertFalse(Season.isOn(LocalDate.of(2027, 1, 16)))
    }
}
