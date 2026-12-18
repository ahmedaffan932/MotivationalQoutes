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
