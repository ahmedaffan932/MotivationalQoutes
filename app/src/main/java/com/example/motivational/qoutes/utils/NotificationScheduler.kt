package com.example.motivational.qoutes.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.ZonedDateTime

object NotificationScheduler {
    const val EXTRA_REMINDER = "reminder"

    fun schedule(context: Context, replaceDaily: Boolean = false) {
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

        if (ReminderPlan.remindersOff(Build.VERSION.SDK_INT, UtilSharedPerefs.getRemindersDeclined(app))) {
            for (reminder in Reminder.values()) {
                existingPendingIntent(app, reminder)?.let {
                    alarmManager.cancel(it)
                    it.cancel()
                }
            }
            return
        }

        val keep = !replaceDaily &&
            ReminderPlan.keepDaily(UtilSharedPerefs.getDailyAt(app), now.toInstant().toEpochMilli()) &&
            existingPendingIntent(app, Reminder.DAILY) != null
        if (!keep) {
            val at = ReminderPlan.nextDaily(now).toInstant().toEpochMilli()
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(app, Reminder.DAILY))
            UtilSharedPerefs.setDailyAt(app, at)
        }
        for ((reminder, time) in ReminderPlan.newYear(now)) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, time.toInstant().toEpochMilli(), pendingIntent(app, reminder)
            )
        }
    }

    private fun reminderIntent(context: Context, reminder: Reminder): Intent {
        val intent = Intent(context, NotificationReceiver::class.java)
            .putExtra(EXTRA_REMINDER, reminder.name)
        if (reminder != Reminder.DAILY) intent.action = reminder.action
        return intent
    }

    private fun existingPendingIntent(context: Context, reminder: Reminder): PendingIntent? {
        return PendingIntent.getBroadcast(
            context, reminder.requestCode, reminderIntent(context, reminder),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun pendingIntent(context: Context, reminder: Reminder): PendingIntent {
        return PendingIntent.getBroadcast(
            context, reminder.requestCode, reminderIntent(context, reminder),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
