package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReviewPromptTest {
    @Test
    fun requiresAtLeastTwoShares() {
        assertFalse(ReviewPrompt.shouldAsk(0, null, "always"))
        assertFalse(ReviewPrompt.shouldAsk(1, null, "always"))
        assertTrue(ReviewPrompt.shouldAsk(2, null, "always"))
    }

    @Test
    fun skipsTheSamePeriodAndAllowsADifferentPeriod() {
        assertFalse(ReviewPrompt.shouldAsk(3, "always", "always"))
        assertFalse(ReviewPrompt.shouldAsk(2, "ny2027", "ny2027"))
        assertTrue(ReviewPrompt.shouldAsk(2, "always", "ny2027"))
        assertTrue(ReviewPrompt.shouldAsk(2, "ny2027", "always"))
    }

    @Test
    fun seasonIncludesBothBoundaryDates() {
        assertEquals("always", ReviewPrompt.period(LocalDate.of(2026, 11, 30)))
        assertEquals("ny2027", ReviewPrompt.period(LocalDate.of(2026, 12, 1)))
        assertEquals("ny2027", ReviewPrompt.period(LocalDate.of(2027, 1, 15)))
        assertEquals("always", ReviewPrompt.period(LocalDate.of(2027, 1, 16)))
    }
}
