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
import android.media.RingtoneManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.activities.FullViewActivity
import com.example.motivational.qoutes.activities.MainActivity
import com.example.motivational.qoutes.activities.SplashActivity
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
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                NotificationScheduler.schedule(context)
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
                pending.finish()
            }
        }
    }

    private fun postReminder(context: Context, reminder: Reminder) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val quote = AppDatabase.getInstance(context).userDao().getRandomObject() ?: return
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val tap: PendingIntent
        val title: String
        val text: String
        if (reminder == Reminder.NEW_YEAR_EVE) {
            title = context.getString(R.string.new_year_eve_notification_title)
            text = context.getString(R.string.new_year_eve_notification_text)
            tap = TaskStackBuilder.create(context)
                .addNextIntent(Intent(context, MainActivity::class.java))
                .addNextIntent(Intent(context, FullViewActivity::class.java).putExtra("cat", SEASON_CATEGORY))
                .getPendingIntent(reminder.requestCode, flags) ?: return
        } else {
            title = if (reminder == Reminder.DAILY) {
                QuoteNotificationText.title(quote.Category, context.getString(R.string.app_name))
            } else {
                context.getString(R.string.new_year_day_notification_title)
            }
            text = quote.Quote
            val intent = Intent(context, SplashActivity::class.java).putExtra("quote", Gson().toJson(quote))
            tap = PendingIntent.getActivity(context, reminder.requestCode, intent, flags)
        }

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
