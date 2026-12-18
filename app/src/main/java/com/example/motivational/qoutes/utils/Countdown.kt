package com.example.motivational.qoutes.utils

import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

sealed class CountdownState {
    data class Days(val days: Int) : CountdownState()
    data class Hours(val hours: Int, val minutes: Int) : CountdownState()
    object Arrived : CountdownState()
}

object Countdown {
    val NEW_YEAR: LocalDateTime = LocalDateTime.of(2027, 1, 1, 0, 0)

    // At exactly two days the label still reads 2 DAYS. The first rounded hours label is 47 H 59 MIN.
    private val firstHoursLabel = NEW_YEAR.minusDays(2).plusMinutes(1)

    fun state(now: LocalDateTime): CountdownState {
        if (now >= NEW_YEAR) return CountdownState.Arrived
        if (now < firstHoursLabel) {
            val days = ChronoUnit.DAYS.between(now.toLocalDate(), NEW_YEAR.toLocalDate())
            return CountdownState.Days(days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        }
        // Midnight is a whole minute, so rounding the start down rounds time remaining up.
        val minutes = ChronoUnit.MINUTES.between(now.truncatedTo(ChronoUnit.MINUTES), NEW_YEAR).toInt()
        return CountdownState.Hours(minutes / 60, minutes % 60)
    }

    fun millisToNextChange(now: LocalDateTime): Long {
        val next = when (state(now)) {
            is CountdownState.Days -> minOf(now.toLocalDate().plusDays(1).atStartOfDay(), firstHoursLabel)
            is CountdownState.Hours -> now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
            CountdownState.Arrived -> return Long.MAX_VALUE
        }
        val nanos = Duration.between(now, next).toNanos()
        return (nanos + 999_999L) / 1_000_000L
    }
}
