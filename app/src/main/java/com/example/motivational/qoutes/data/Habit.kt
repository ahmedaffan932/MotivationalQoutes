package com.example.motivational.qoutes.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Days in a row with at least one quote read. */
data class Streak(val current: Int, val best: Int, val today: Boolean) {
    companion object {
        val NONE = Streak(0, 0, false)

        /** A streak that ended yesterday still counts: there is time left to keep it. */
        fun of(daysRead: Collection<Long>, today: Long): Streak {
            // A clock that was once set ahead must not leave a streak in the future.
            val days = daysRead.filterTo(HashSet()) { it <= today }
            if (days.isEmpty()) return NONE
            val last = if (today in days) today else today - 1
            var current = 0
            while (last - current in days) current++

            var best = 0
            var run = 0
            var previous: Long? = null
            for (day in days.sorted()) {
                run = if (previous != null && day == previous + 1) run + 1 else 1
                best = maxOf(best, run)
                previous = day
            }
            return Streak(current, best, today in days)
        }
    }
}

/** Monday to Sunday, as far as the week has gone. */
data class Week(
    val start: LocalDate,
    val today: LocalDate,
    val days: Map<LocalDate, DayLog>,
    val streak: Streak,
) {
    val daysRead get() = days.values.count { it.read > 0 }
    val read get() = days.values.sumOf { it.read }
    val saved get() = days.values.sumOf { it.saved }
    val shared get() = days.values.sumOf { it.shared }

    /** Too little to show off would make a sad card. */
    val worthSharing get() = daysRead >= 2 && read >= 5

    companion object {
        fun startOf(date: LocalDate): LocalDate =
            date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
}

/** A week and the quote that stands for it on the recap card. */
data class Recap(val week: Week, val quote: Quote)
