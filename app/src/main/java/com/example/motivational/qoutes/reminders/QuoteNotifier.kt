package com.example.motivational.qoutes.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.TaskStackBuilder
import androidx.core.content.ContextCompat
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.activities.FullViewActivity
import com.example.motivational.qoutes.activities.MainActivity
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.reader.FeedRequest
import com.example.motivational.qoutes.share.ShareActivity
import com.example.motivational.qoutes.utils.Events
import com.example.motivational.qoutes.widget.QuoteWidgets
import com.example.motivational.qoutes.widget.inBackground

/** The daily quote as a notification: tap to read it, or Share and Save without opening the app. */
object QuoteNotifier {
    const val CHANNEL = "daily_quote"
    private const val FIRST_ID = 4100

    fun canNotify(context: Context): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(CHANNEL) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun show(context: Context, quote: Quote, slot: Int, saved: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 && ActivityCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)

        val title = quote.author.ifBlank { context.getString(R.string.channel_daily) }
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_quote_mark)
            .setColor(ContextCompat.getColor(context, R.color.clr_dark_orange))
            .setContentTitle(title)
            .setContentText(quote.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(quote.text))
            .setContentIntent(openIntent(context, quote, slot))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(R.drawable.ic_share_menu, context.getString(R.string.share), shareIntent(context, quote, slot))
        if (saved) builder.setSubText(context.getString(R.string.saved))
        else builder.addAction(R.drawable.ic_heart, context.getString(R.string.save), saveIntent(context, quote, slot))

        NotificationManagerCompat.from(context).notify(FIRST_ID + slot, builder.build())
        if (!saved) {
            Events.log(context, Events.NOTIFICATION_SHOWN, "quote_id" to QuoteIds.label(quote.id))
        }
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Earlier versions made a new, untitled channel for every category.
        manager.notificationChannels
            .filter { it.name == "Channel human readable title" || it.id == "my_channel_id" }
            .forEach { manager.deleteNotificationChannel(it.id) }
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.channel_daily),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(R.string.channel_daily_description) }
        )
    }

    private fun openIntent(context: Context, quote: Quote, slot: Int): PendingIntent {
        val reader = FullViewActivity.intent(
            context,
            FeedRequest(FeedRequest.Kind.SINGLE, quoteId = quote.id),
            FullViewActivity.SOURCE_NOTIFICATION,
        )
        return checkNotNull(
            TaskStackBuilder.create(context)
                .addNextIntent(Intent(context, MainActivity::class.java))
                .addNextIntent(reader)
                .getPendingIntent(slot, FLAGS)
        )
    }

    private fun shareIntent(context: Context, quote: Quote, slot: Int): PendingIntent =
        PendingIntent.getActivity(
            // An update keeps the flags of a pending intent that exists, so changed flags need a new number.
            context, 30 + slot,
            ShareActivity.outsideIntent(context, quote.id, "notification"),
            FLAGS
        )

    private fun saveIntent(context: Context, quote: Quote, slot: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, 20 + slot,
            Intent(context, SaveQuoteReceiver::class.java)
                .putExtra(SaveQuoteReceiver.EXTRA_ID, quote.id)
                .putExtra(SaveQuoteReceiver.EXTRA_SLOT, slot),
            FLAGS
        )

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
}

/** The Save button on the notification. */
class SaveQuoteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        val slot = intent.getIntExtra(EXTRA_SLOT, 0)
        val app = context.applicationContext
        inBackground {
            val repository = QuoteRepository.get(app)
            val quote = repository.byId(id) ?: return@inBackground
            repository.setFavourite(quote, true)
            Events.log(app, Events.NOTIFICATION_SAVE, "quote_id" to QuoteIds.label(id))
            QuoteNotifier.show(app, quote, slot, saved = true)
            QuoteWidgets.refresh(app)
        }
    }

    companion object {
        const val EXTRA_ID = "quote_id"
        const val EXTRA_SLOT = "slot"
    }
}
