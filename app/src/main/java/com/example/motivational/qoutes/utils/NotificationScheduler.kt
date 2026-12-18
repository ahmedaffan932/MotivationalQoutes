package com.example.motivational.qoutes.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.ZonedDateTime

object NotificationScheduler {
    const val EXTRA_REMINDER = "reminder"

    fun schedule(context: Context) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = ZonedDateTime.now()

        // Mutability is part of PendingIntent identity. Retire the previous version's alarm.
        PendingIntent.getBroadcast(
            app, Reminder.DAILY.requestCode, Intent(app, NotificationReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_MUTABLE
        )?.let { legacy ->
            alarmManager.cancel(legacy)
            legacy.cancel()
        }

        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP, ReminderPlan.nextDaily(now).toInstant().toEpochMilli(),
            AlarmManager.INTERVAL_DAY, pendingIntent(app, Reminder.DAILY)
        )
        for ((reminder, time) in ReminderPlan.newYear(now)) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, time.toInstant().toEpochMilli(), pendingIntent(app, reminder)
            )
        }
    }

    private fun pendingIntent(context: Context, reminder: Reminder): PendingIntent {
        val intent = Intent(context, NotificationReceiver::class.java)
            .putExtra(EXTRA_REMINDER, reminder.name)
        if (reminder != Reminder.DAILY) intent.action = reminder.action
        return PendingIntent.getBroadcast(
            context, reminder.requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
