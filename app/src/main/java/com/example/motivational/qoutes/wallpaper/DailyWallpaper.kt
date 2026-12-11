package com.example.motivational.qoutes.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.reminders.ReminderTimes
import com.example.motivational.qoutes.share.Background
import com.example.motivational.qoutes.share.CardDesign
import com.example.motivational.qoutes.share.CardDesigns
import com.example.motivational.qoutes.share.CardRenderer
import com.example.motivational.qoutes.share.CardSize
import com.example.motivational.qoutes.share.CardText
import com.example.motivational.qoutes.utils.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Today's quote as the wallpaper, with another design every day. Off until someone turns it on. */
object DailyWallpaper {
    private const val NAME = "daily_wallpaper"
    private const val MINUTE_AFTER_MIDNIGHT = 3

    /** Photo designs stay out: they would hide that the wallpaper changes, and they are the heaviest. */
    private val designs = CardDesigns.all.filter { it.background !is Background.Photo }

    fun isPossible(context: Context): Boolean = WallpaperManager.getInstance(context)
        .let { it.isWallpaperSupported && it.isSetWallpaperAllowed }

    internal fun designFor(date: LocalDate): CardDesign =
        designs[Math.floorMod(date.toEpochDay(), designs.size.toLong()).toInt()]

    /** Makes the job match the setting. */
    fun sync(context: Context, policy: ExistingPeriodicWorkPolicy) {
        val manager = WorkManager.getInstance(context)
        if (!Prefs.get(context).wallpaperOn) {
            manager.cancelUniqueWork(NAME)
            return
        }
        val at = ReminderTimes.next(ZonedDateTime.now(), MINUTE_AFTER_MIDNIGHT).toInstant().toEpochMilli()
        manager.enqueueUniquePeriodicWork(
            NAME, policy,
            PeriodicWorkRequestBuilder<WallpaperWorker>(1, TimeUnit.DAYS).setNextScheduleTimeOverride(at).build()
        )
    }

    /** False when the phone refused, for example because of a work profile. */
    suspend fun apply(context: Context, date: LocalDate = LocalDate.now()): Boolean {
        val prefs = Prefs.get(context)
        val quote = QuoteRepository.get(context).today(date).firstOrNull() ?: return false
        val card = withContext(Dispatchers.Default) {
            CardRenderer(context).render(
                CardText(quote.text, quote.author, context.getString(R.string.app_name)),
                designFor(date),
                CardSize.wallpaper(prefs.screenWidth, prefs.screenHeight),
            )
        }
        return withContext(Dispatchers.IO) {
            try {
                WallpaperManager.getInstance(context).setBitmap(card, null, true, prefs.wallpaperWhere) != 0
            } catch (e: IOException) {
                Log.w("DailyWallpaper", "No space for the wallpaper", e)
                false
            } catch (e: SecurityException) {
                Log.w("DailyWallpaper", "The wallpaper may not be changed", e)
                false
            }
        }
    }
}

class WallpaperWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Prefs.get(applicationContext).wallpaperOn) return Result.success()
        DailyWallpaper.apply(applicationContext)
        DailyWallpaper.sync(applicationContext, ExistingPeriodicWorkPolicy.UPDATE)
        return Result.success()
    }
}
