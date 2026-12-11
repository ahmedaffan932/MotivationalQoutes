package com.example.motivational.qoutes.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.motivational.qoutes.utils.Prefs
import com.example.motivational.qoutes.wallpaper.DailyWallpaper
import com.example.motivational.qoutes.widget.QuoteWidgets
import com.example.motivational.qoutes.widget.WidgetWorker
import com.example.motivational.qoutes.widget.inBackground
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * One daily job per chosen time. WorkManager keeps the jobs across restarts and app updates, and
 * each run aims the next one at the exact clock time, so the hour never drifts.
 */
object ReminderScheduler {

    /** Makes the jobs match the settings. Cheap, and safe to call at any time. */
    fun sync(context: Context) {
        val prefs = Prefs.get(context)
        val times = if (prefs.remindersOn) prefs.reminderTimes else emptyList()
        for (slot in 0 until ReminderTimes.MAX) {
            val minute = times.getOrNull(slot)
            if (minute == null) WorkManager.getInstance(context).cancelUniqueWork(nameOf(slot))
            else schedule(context, slot, minute)
        }
    }

    internal fun schedule(context: Context, slot: Int, minuteOfDay: Int) {
        val at = ReminderTimes.next(ZonedDateTime.now(), minuteOfDay).toInstant().toEpochMilli()
        val request = PeriodicWorkRequestBuilder<DailyQuoteWorker>(1, TimeUnit.DAYS)
            .setNextScheduleTimeOverride(at)
            .setInputData(workDataOf(DailyQuoteWorker.KEY_SLOT to slot))
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            nameOf(slot), ExistingPeriodicWorkPolicy.UPDATE, request
        )
    }

    private fun nameOf(slot: Int) = "daily_quote_$slot"
}

/** The clock moved or the app was updated, so the next times have to be worked out again. */
class ClockChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                ReminderScheduler.sync(context)
                val app = context.applicationContext
                DailyWallpaper.sync(app, ExistingPeriodicWorkPolicy.UPDATE)
                if (QuoteWidgets.count(app) > 0) {
                    WidgetWorker.schedule(app, ExistingPeriodicWorkPolicy.UPDATE)
                    inBackground { QuoteWidgets.refresh(app) }
                }
            }
        }
    }
}
