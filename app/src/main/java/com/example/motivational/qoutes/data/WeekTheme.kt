package com.example.motivational.qoutes.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

/** One subject for everybody each week, Monday to Sunday. Comes from the library, so it works offline. */
object WeekTheme {
    const val SIZE = 50

    private val rotation = listOf(
        "courage", "kindness", "discipline", "friendship", "confidence", "wisdom", "healing", "success",
        "peace", "purpose", "happiness", "change", "strength", "love", "study", "dreams", "gratitude",
        "motivation", "family", "hope", "mind", "affirmations", "life",
    )

    fun slugFor(date: LocalDate): String {
        val monday = Week.startOf(date)
        val days = (0L..6L).map { monday.plusDays(it) }
        for (day in days) occasion(day)?.let { return it }
        return rotation[Math.floorMod(Math.floorDiv(monday.toEpochDay(), 7L), rotation.size.toLong()).toInt()]
    }

    /** Days many people look for the right words for. */
    private fun occasion(day: LocalDate): String? = when {
        day.month == Month.JANUARY && day.dayOfMonth == 1 -> "change"
        day.month == Month.FEBRUARY && day.dayOfMonth == 14 -> "love"
        day.month == Month.MAY && day == nthSunday(day, 2) -> "family"
        day.month == Month.JULY && day.dayOfMonth == 30 -> "friendship"
        day.month == Month.OCTOBER && day.dayOfMonth == 5 -> "education"
        day.month == Month.NOVEMBER && day == fourthThursday(day) -> "gratitude"
        else -> null
    }

    private fun nthSunday(day: LocalDate, n: Int) =
        day.with(TemporalAdjusters.dayOfWeekInMonth(n, DayOfWeek.SUNDAY))

    private fun fourthThursday(day: LocalDate) =
        day.with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY))
}
