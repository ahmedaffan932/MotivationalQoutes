package com.example.motivational.qoutes.activities

import com.example.motivational.qoutes.database.QuotModel
import org.junit.Assert.assertEquals
import org.junit.Test

class PageIdTest {
    private fun row(id: Int) = QuotModel(id, "", "", 0.0, "", emptyList(), wall = 0)

    @Test
    fun quoteKeepsItsIdWhenItMoves() {
        val quote = row(42)
        assertEquals(42L, pageId(quote, 0))
        assertEquals(42L, pageId(quote, 3))
    }

    @Test
    fun wishKeepsItsNegativeId() {
        assertEquals(-7L, pageId(row(-7), 0))
    }

    @Test
    fun fillerIdsDependOnPosition() {
        assertEquals(Long.MIN_VALUE, pageId(null, 0))
        assertEquals(Long.MIN_VALUE + 1, pageId(null, 1))
    }
}
