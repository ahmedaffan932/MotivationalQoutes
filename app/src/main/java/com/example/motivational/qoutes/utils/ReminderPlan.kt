package com.example.motivational.qoutes.utils

import java.time.LocalDate
import java.time.ZonedDateTime

enum class Reminder(val action: String, val requestCode: Int) {
    DAILY("com.example.motivational.qoutes.reminder.DAILY", 0),
    NEW_YEAR_EVE("com.example.motivational.qoutes.reminder.NY_EVE", 201),
    NEW_YEAR_DAY("com.example.motivational.qoutes.reminder.NY_DAY", 202)
}

object ReminderPlan {
    const val DAILY_HOUR = 9

    fun remindersOff(sdk: Int, declined: Boolean): Boolean = sdk < 33 && declined

    /** How late Android may still deliver a daily alarm before it counts as lost. */
    const val DAILY_GRACE_MILLIS = 3L * 60 * 60 * 1000

    /**
     * Whether a daily alarm set for [dailyAt] can be left alone at [now] (both epoch millis): it is
     * still ahead, or only a little late. A PendingIntent outlives its fired alarm, so it alone
     * cannot tell.
     */
    fun keepDaily(dailyAt: Long, now: Long): Boolean = dailyAt > 0 && now < dailyAt + DAILY_GRACE_MILLIS

    fun nextDaily(now: ZonedDateTime): ZonedDateTime {
        val today = now.toLocalDate()
        val morning = today.atTime(DAILY_HOUR, 0).atZone(now.zone)
        return if (now.isBefore(morning)) morning
        else today.plusDays(1).atTime(DAILY_HOUR, 0).atZone(now.zone)
    }

    fun newYear(now: ZonedDateTime): List<Pair<Reminder, ZonedDateTime>> {
        if (!Season.isOn(now.toLocalDate())) return emptyList()
        return listOf(
            Reminder.NEW_YEAR_EVE to LocalDate.of(2026, 12, 31).atTime(18, 0).atZone(now.zone),
            Reminder.NEW_YEAR_DAY to LocalDate.of(2027, 1, 1).atTime(9, 0).atZone(now.zone)
        ).filter { (_, time) -> time.isAfter(now) }
    }
}
