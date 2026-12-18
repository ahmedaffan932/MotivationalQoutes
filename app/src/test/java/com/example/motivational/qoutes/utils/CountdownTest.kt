package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class CountdownTest {
    @Test
    fun countsCalendarDaysUntilTheHoursLabelFits() {
        assertEquals(CountdownState.Days(13), Countdown.state(LocalDateTime.parse("2026-12-19T10:00")))
        val twoDays = LocalDateTime.parse("2026-12-30T00:00")
        assertEquals(CountdownState.Days(2), Countdown.state(twoDays))
        assertEquals(CountdownState.Days(2), Countdown.state(twoDays.plusSeconds(59)))
        assertEquals(60_000L, Countdown.millisToNextChange(twoDays))
        assertEquals(CountdownState.Hours(47, 59), Countdown.state(twoDays.plusMinutes(1)))
        assertEquals(CountdownState.Hours(24, 1), Countdown.state(LocalDateTime.parse("2026-12-30T23:59")))
    }

    @Test
    fun roundsTheLastMinuteUpUntilMidnight() {
        val midnight = LocalDateTime.parse("2027-01-01T00:00")
        assertEquals(CountdownState.Hours(0, 1), Countdown.state(midnight.minusSeconds(30)))
        assertEquals(CountdownState.Hours(0, 1), Countdown.state(midnight.minusNanos(1)))
        assertEquals(CountdownState.Arrived, Countdown.state(midnight))
        assertEquals(CountdownState.Arrived, Countdown.state(midnight.plusDays(1)))
    }

    @Test
    fun refreshesAtTheNextLabelBoundary() {
        assertEquals(3_600_000L, Countdown.millisToNextChange(LocalDateTime.parse("2026-12-19T23:00")))
        assertEquals(30_000L, Countdown.millisToNextChange(LocalDateTime.parse("2026-12-31T10:00:30")))
        assertEquals(Long.MAX_VALUE, Countdown.millisToNextChange(LocalDateTime.parse("2027-01-01T00:00")))
    }
}
