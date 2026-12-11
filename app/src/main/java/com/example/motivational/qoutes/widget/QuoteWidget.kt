package com.example.motivational.qoutes.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.app.TaskStackBuilder
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.activities.FullViewActivity
import com.example.motivational.qoutes.activities.MainActivity
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.reader.FeedRequest
import com.example.motivational.qoutes.reminders.ReminderTimes
import com.example.motivational.qoutes.share.ShareActivity
import com.example.motivational.qoutes.utils.Events
import com.example.motivational.qoutes.utils.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Runs [block] off the main thread and keeps the broadcast alive until it is done. */
internal fun BroadcastReceiver.inBackground(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            block()
        } finally {
            pending?.finish()
        }
    }
}

/** Today's quote on the home screen, with buttons for another one, saving and sharing. */
class QuoteWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ACTION_NEXT -> inBackground { QuoteWidgets.next(app) }
            ACTION_SAVE -> inBackground { QuoteWidgets.toggleSaved(app, intent.getLongExtra(EXTRA_QUOTE_ID, 0L)) }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onEnabled(context: Context) {
        Events.log(context, Events.WIDGET_ADD)
        WidgetWorker.schedule(context, ExistingPeriodicWorkPolicy.UPDATE)
    }

    override fun onDisabled(context: Context) {
        Events.log(context, Events.WIDGET_REMOVE)
        WidgetWorker.cancel(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // Never cancel and enqueue here: that makes WorkManager switch a component off and on, which
        // the system answers with another onUpdate, and so on.
        WidgetWorker.schedule(context, ExistingPeriodicWorkPolicy.KEEP)
        refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context)

    private fun refresh(context: Context) {
        val app = context.applicationContext
        inBackground { QuoteWidgets.refresh(app) }
    }

    companion object {
        const val ACTION_NEXT = "com.example.motivational.qoutes.widget.NEXT"
        const val ACTION_SAVE = "com.example.motivational.qoutes.widget.SAVE"
        const val EXTRA_QUOTE_ID = "quote_id"
    }
}

/** Puts the new day's quote on the widget just after midnight. */
class WidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        QuoteWidgets.refresh(applicationContext)
        if (QuoteWidgets.count(applicationContext) > 0) {
            schedule(applicationContext, ExistingPeriodicWorkPolicy.UPDATE)
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "quote_widget"
        private const val MINUTE_AFTER_MIDNIGHT = 1

        fun schedule(context: Context, policy: ExistingPeriodicWorkPolicy) {
            val at = ReminderTimes.next(ZonedDateTime.now(), MINUTE_AFTER_MIDNIGHT).toInstant().toEpochMilli()
            val request = PeriodicWorkRequestBuilder<WidgetWorker>(1, TimeUnit.DAYS)
                .setNextScheduleTimeOverride(at)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, policy, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}

object QuoteWidgets {
    private val backgrounds = intArrayOf(
        R.drawable.bg_widget_0, R.drawable.bg_widget_1, R.drawable.bg_widget_2,
        R.drawable.bg_widget_3, R.drawable.bg_widget_4,
    )

    // Below this the buttons would squeeze the quote out.
    private const val FULL_WIDTH_DP = 200
    private const val FULL_HEIGHT_DP = 130
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    /** Null on the few devices that have no home screen widgets at all. */
    private fun manager(context: Context): AppWidgetManager? = AppWidgetManager.getInstance(context)

    private fun ids(context: Context): IntArray =
        manager(context)?.getAppWidgetIds(ComponentName(context, QuoteWidget::class.java)) ?: IntArray(0)

    fun count(context: Context): Int = ids(context).size

    fun canPin(context: Context): Boolean = manager(context)?.isRequestPinAppWidgetSupported == true

    /** Asks the launcher to add the widget. False when it cannot be asked. */
    fun pin(context: Context): Boolean = canPin(context) &&
        manager(context)?.requestPinAppWidget(ComponentName(context, QuoteWidget::class.java), null, null) == true

    /** Adds the widget, or explains how where the launcher does not take requests. */
    fun offer(context: Context) {
        if (pin(context)) return
        val how = context.getString(R.string.widget_how, context.getString(R.string.app_name))
        Toast.makeText(context, how, Toast.LENGTH_LONG).show()
    }

    suspend fun refresh(context: Context) {
        val manager = manager(context) ?: return
        val ids = ids(context)
        if (ids.isEmpty()) return
        val repository = QuoteRepository.get(context)
        val today = LocalDate.now()
        val step = step(context, today)
        val quotes = repository.today(today)
        val quote = quotes.getOrNull(Math.floorMod(step, quotes.size.coerceAtLeast(1))) ?: return
        val saved = quote.id in repository.favouriteIds()
        val background = backgrounds[Math.floorMod(today.toEpochDay() + step, backgrounds.size.toLong()).toInt()]
        for (id in ids) {
            manager.updateAppWidget(id, views(context, quote, saved, background, manager.getAppWidgetOptions(id)))
        }
    }

    suspend fun next(context: Context) {
        val today = LocalDate.now()
        val prefs = Prefs.get(context)
        prefs.widgetStep = step(context, today) + 1
        prefs.widgetDay = today.toEpochDay()
        Events.log(context, Events.WIDGET_NEXT)
        refresh(context)
    }

    suspend fun toggleSaved(context: Context, quoteId: Long) {
        val repository = QuoteRepository.get(context)
        val quote = repository.byId(quoteId) ?: return
        repository.setFavourite(quote, quoteId !in repository.favouriteIds())
        refresh(context)
    }

    /** Starts over each morning with the same quote the first reminder brings. */
    private fun step(context: Context, today: LocalDate): Int {
        val prefs = Prefs.get(context)
        return if (prefs.widgetDay == today.toEpochDay()) prefs.widgetStep else 0
    }

    /** From Android 12 on the launcher picks the layout, before that the app does. */
    internal fun views(
        context: Context, quote: Quote, saved: Boolean, background: Int, options: Bundle
    ): RemoteViews {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return viewsFor(context, quote, saved, background, options)
        }
        return RemoteViews(
            mapOf(
                SizeF(120f, 60f) to small(context, quote, background),
                SizeF(FULL_WIDTH_DP.toFloat(), FULL_HEIGHT_DP.toFloat()) to full(context, quote, saved, background),
            )
        )
    }

    internal fun viewsFor(
        context: Context, quote: Quote, saved: Boolean, background: Int, options: Bundle
    ): RemoteViews {
        // Upright: the smallest width goes with the largest height.
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, FULL_WIDTH_DP)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, FULL_HEIGHT_DP)
        return if (width >= FULL_WIDTH_DP && height >= FULL_HEIGHT_DP) full(context, quote, saved, background)
        else small(context, quote, background)
    }

    /** Words and author in one block, so they shrink together. */
    private fun small(context: Context, quote: Quote, background: Int) =
        RemoteViews(context.packageName, R.layout.widget_quote_small).apply {
            fill(context, quote, background)
            val author = if (quote.author.isBlank()) "" else "\n" + context.getString(R.string.author_line, quote.author)
            setTextViewText(R.id.widgetQuote, quote.text + author)
        }

    private fun full(context: Context, quote: Quote, saved: Boolean, background: Int) =
        RemoteViews(context.packageName, R.layout.widget_quote).apply {
            fill(context, quote, background)
            setTextViewText(R.id.widgetQuote, quote.text)
            setTextViewText(R.id.widgetAuthor, quote.author)
            setImageViewResource(R.id.widgetSave, if (saved) R.drawable.ic_heart else R.drawable.ic_heart_outline)
            setContentDescription(
                R.id.widgetSave,
                context.getString(if (saved) R.string.remove_favourite else R.string.add_favourite)
            )
            setOnClickPendingIntent(R.id.widgetNext, broadcast(context, QuoteWidget.ACTION_NEXT, quote))
            setOnClickPendingIntent(R.id.widgetSave, broadcast(context, QuoteWidget.ACTION_SAVE, quote))
            setOnClickPendingIntent(
                R.id.widgetShare,
                PendingIntent.getActivity(
                    context, 50, ShareActivity.outsideIntent(context, quote.id, "widget"), FLAGS
                )
            )
        }

    private fun RemoteViews.fill(context: Context, quote: Quote, background: Int) {
        setInt(android.R.id.background, "setBackgroundResource", background)
        setOnClickPendingIntent(android.R.id.background, open(context, quote))
    }

    private fun broadcast(context: Context, action: String, quote: Quote): PendingIntent =
        PendingIntent.getBroadcast(
            context, 41,
            Intent(context, QuoteWidget::class.java).setAction(action).putExtra(QuoteWidget.EXTRA_QUOTE_ID, quote.id),
            FLAGS
        )

    private fun open(context: Context, quote: Quote): PendingIntent = checkNotNull(
        TaskStackBuilder.create(context)
            .addNextIntent(Intent(context, MainActivity::class.java))
            .addNextIntent(
                FullViewActivity.intent(
                    context,
                    FeedRequest(FeedRequest.Kind.SINGLE, quoteId = quote.id),
                    FullViewActivity.SOURCE_WIDGET,
                )
            )
            .getPendingIntent(42, FLAGS)
    )
}
