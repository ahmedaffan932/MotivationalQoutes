package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderPlanTest {
    private fun karachi(time: String) = LocalDateTime.parse(time).atZone(ZoneId.of("Asia/Karachi"))

    @Test
    fun declinedRemindersAreOffOnlyBelowAndroid13() {
        assertTrue(ReminderPlan.remindersOff(32, declined = true))
        assertFalse(ReminderPlan.remindersOff(33, declined = true))
        assertFalse(ReminderPlan.remindersOff(30, declined = false))
    }

    @Test
    fun aDailyAlarmIsKeptUntilItIsThreeHoursLate() {
        val at = karachi("2026-12-20T09:00").toInstant().toEpochMilli()
        val hour = 60L * 60 * 1000
        assertTrue(ReminderPlan.keepDaily(at, at - 5 * hour))
        assertTrue(ReminderPlan.keepDaily(at, at + 3 * hour - 1))
        assertFalse(ReminderPlan.keepDaily(at, at + 3 * hour))
        assertFalse(ReminderPlan.keepDaily(0L, at))
    }

    @Test
    fun dailyUsesTheNextLocalNine() {
        val today = karachi("2026-12-20T09:00")
        val tomorrow = karachi("2026-12-21T09:00")
        assertEquals(today, ReminderPlan.nextDaily(karachi("2026-12-20T08:59:59")))
        assertEquals(tomorrow, ReminderPlan.nextDaily(today))
        assertEquals(tomorrow, ReminderPlan.nextDaily(karachi("2026-12-20T23:30")))
    }

    @Test
    fun dailyKeepsNineAcrossTheSpringClockChange() {
        val before = ZonedDateTime.parse("2027-03-14T01:00-05:00[America/New_York]")
        val morning = ZonedDateTime.parse("2027-03-14T09:00-04:00[America/New_York]")
        assertEquals(morning, ReminderPlan.nextDaily(before))
    }

    @Test
    fun newYearOnlyIncludesFutureRemindersDuringTheSeason() {
        val eve = Reminder.NEW_YEAR_EVE to karachi("2026-12-31T18:00")
        val day = Reminder.NEW_YEAR_DAY to karachi("2027-01-01T09:00")
        assertTrue(ReminderPlan.newYear(karachi("2026-11-30T10:00")).isEmpty())
        assertEquals(listOf(eve, day), ReminderPlan.newYear(karachi("2026-12-20T10:00")))
        assertEquals(listOf(day), ReminderPlan.newYear(eve.second))
        assertTrue(ReminderPlan.newYear(day.second).isEmpty())
    }

    @Test
    fun remindersHaveDistinctRequestCodesAndActions() {
        val reminders = Reminder.values()
        assertEquals(reminders.size, reminders.map { it.requestCode }.toSet().size)
        assertEquals(reminders.size, reminders.map { it.action }.toSet().size)
    }
}
