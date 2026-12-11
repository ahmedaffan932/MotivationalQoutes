package com.example.motivational.qoutes.reminders

import android.content.Context
import android.text.format.DateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Calendar

object ReminderTimes {
    const val MAX = 3
    private const val DAY_MINUTES = 24 * 60

    /** A quote for breakfast is not wanted at dinner, so a phone that was off skips that one. */
    private const val MAX_LATE_MINUTES = 180
    private const val MAX_EARLY_MINUTES = 5

    /** The next time the clock shows [minuteOfDay]. Follows the clock through time zones and DST. */
    fun next(now: ZonedDateTime, minuteOfDay: Int): ZonedDateTime {
        fun on(date: LocalDate) =
            date.atTime(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)).atZone(now.zone)

        val today = on(now.toLocalDate())
        return if (today.isAfter(now)) today else on(now.toLocalDate().plusDays(1))
    }

    fun isOnTime(now: LocalTime, minuteOfDay: Int): Boolean {
        val late = Math.floorMod(now.hour * 60 + now.minute - minuteOfDay, DAY_MINUTES)
        return late <= MAX_LATE_MINUTES || late >= DAY_MINUTES - MAX_EARLY_MINUTES
    }

    fun format(context: Context, minuteOfDay: Int): String {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            set(Calendar.MINUTE, minuteOfDay % 60)
        }
        return DateFormat.getTimeFormat(context).format(calendar.time)
    }
}
