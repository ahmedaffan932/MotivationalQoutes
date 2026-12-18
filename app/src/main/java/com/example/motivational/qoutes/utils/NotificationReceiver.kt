package com.example.motivational.qoutes.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TaskStackBuilder
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.SQLException
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.activities.FullViewActivity
import com.example.motivational.qoutes.activities.MainActivity
import com.example.motivational.qoutes.database.AppDatabase
import com.example.motivational.qoutes.database.SEASON_CATEGORY
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                NotificationScheduler.schedule(context, replaceDaily = true)
                return
            }
        }
        val reminder = when (val name = intent.getStringExtra(NotificationScheduler.EXTRA_REMINDER)) {
            null -> Reminder.DAILY
            else -> Reminder.values().firstOrNull { it.name == name } ?: return
        }

        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                postReminder(app, reminder)
            } finally {
                try {
                    if (reminder == Reminder.DAILY) NotificationScheduler.schedule(app, replaceDaily = true)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    private fun postReminder(context: Context, reminder: Reminder) {
        if (ReminderPlan.remindersOff(Build.VERSION.SDK_INT, UtilSharedPerefs.getRemindersDeclined(context))) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val destination = Intent(context, FullViewActivity::class.java)
        val title: String
        val text: String
        if (reminder == Reminder.NEW_YEAR_EVE) {
            title = context.getString(R.string.new_year_eve_notification_title)
            text = context.getString(R.string.new_year_eve_notification_text)
            destination.putExtra("cat", SEASON_CATEGORY)
        } else {
            val quote = try {
                AppDatabase.getInstance(context).userDao().getRandomObject()
            } catch (e: SQLException) {
                Log.w("NotificationReceiver", "Could not read quote for $reminder", e)
                return
            } catch (e: IllegalStateException) {
                Log.w("NotificationReceiver", "Could not read quote for $reminder", e)
                return
            } ?: return
            title = if (reminder == Reminder.DAILY) {
                QuoteNotificationText.title(quote.Category, context.getString(R.string.app_name))
            } else {
                context.getString(R.string.new_year_day_notification_title)
            }
            text = quote.Quote
            destination.putExtra("quote", Gson().toJson(quote)).putExtra("cat", quote.Category)
        }
        val tap = TaskStackBuilder.create(context)
            .addNextIntent(Intent(context, MainActivity::class.java))
            .addNextIntent(destination)
            .getPendingIntent(reminder.requestCode, flags) ?: return

        val channel = if (reminder == Reminder.DAILY) {
            NotificationChannel(
                "daily_quote", context.getString(R.string.daily_quote_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.daily_quote_channel_description)
            }
        } else {
            NotificationChannel(
                "new_year", context.getString(R.string.new_year_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        }
        manager.createNotificationChannel(channel)
        val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val small = if (dark) R.layout.small_custom_notification_layout_dark
            else R.layout.small_custom_notification_layout_light
        val large = if (dark) R.layout.custom_notification_layout_dark
            else R.layout.custom_notification_layout_light
        val notification = NotificationCompat.Builder(context, channel.id)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setCustomContentView(notificationView(context, small, title, text))
            .setCustomBigContentView(notificationView(context, large, title, text))
            .build()
        val id = when (reminder) {
            Reminder.DAILY -> 123456
            Reminder.NEW_YEAR_EVE -> 123457
            Reminder.NEW_YEAR_DAY -> 123458
        }
        manager.notify(id, notification)
    }

    private fun notificationView(context: Context, layout: Int, title: String, text: String) =
        RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.tv_title, title)
            setTextViewText(R.id.tv_short_desc, text)
        }
}
