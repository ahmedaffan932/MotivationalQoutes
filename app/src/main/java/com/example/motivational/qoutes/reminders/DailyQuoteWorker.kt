package com.example.motivational.qoutes.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.utils.Prefs
import java.time.LocalTime

class DailyQuoteWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = Prefs.get(applicationContext)
        val slot = inputData.getInt(KEY_SLOT, 0)
        val minute = prefs.reminderTimes.getOrNull(slot)
        if (!prefs.remindersOn || minute == null) return Result.success()

        if (ReminderTimes.isOnTime(LocalTime.now(), minute)) {
            // Each time of day gets its own quote, the same ones the home screen shows today.
            QuoteRepository.get(applicationContext).today().getOrNull(slot)
                ?.let { QuoteNotifier.show(applicationContext, it, slot) }
        }
        ReminderScheduler.schedule(applicationContext, slot, minute)
        return Result.success()
    }

    companion object {
        const val KEY_SLOT = "slot"
    }
}
