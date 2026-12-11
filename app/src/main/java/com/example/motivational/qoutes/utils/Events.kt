package com.example.motivational.qoutes.utils

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics

/** Every analytics event the app sends, in one place. No free text and nothing personal. */
object Events {
    const val FIRST_TIME_USER = "FirstTimeUser"
    const val RETURNING_USER = "RetainedUser"
    const val FIRST_QUOTE_SEEN = "first_quote_seen"
    const val FAVOURITE_ADD = "favourite_add"
    const val FAVOURITE_REMOVE = "favourite_remove"
    const val SEARCH = "quote_search"
    const val TOPIC_OPEN = "topic_open"
    const val NOTIFICATION_SHOWN = "quote_notification_shown"
    const val NOTIFICATION_OPEN = "quote_notification_open"
    const val NOTIFICATION_SAVE = "quote_notification_save"
    const val REMINDER_ON = "reminder_on"
    const val REMINDER_OFF = "reminder_off"
    const val SHARE_OPEN = "share_open"
    const val SHARE_TARGET = "share_target"
    const val SHARE_SAVE = "share_save"
    const val LINK_OPEN = "link_open"
    const val INSTALL_FROM_SHARE = "install_from_share"
    const val START_STEP = "start_step"
    const val START_DONE = "start_done"
    const val TOPICS_CHOSEN = "topics_chosen"
    const val COLLECTION_NEW = "collection_new"
    const val COLLECTION_ADD = "collection_add"
    const val STREAK_DAY = "streak_day"
    const val RECAP_OPEN = "recap_open"
    const val WIDGET_ADD = "widget_add"
    const val WIDGET_REMOVE = "widget_remove"
    const val WIDGET_OPEN = "widget_open"
    const val WIDGET_NEXT = "widget_next"
    const val REVIEW_ASKED = "review_asked"
    const val STUDIO_SAVE = "studio_save"
    const val WEEK_OPEN = "week_open"
    const val WALLPAPER_ON = "daily_wallpaper_on"
    const val WALLPAPER_OFF = "daily_wallpaper_off"

    fun log(context: Context, name: String, vararg params: Pair<String, Any?>) {
        // Analytics must never be the reason a screen fails to open.
        try {
            val bundle = Bundle()
            for ((key, value) in params) {
                when (value) {
                    null -> Unit
                    is Int -> bundle.putLong(key, value.toLong())
                    is Long -> bundle.putLong(key, value)
                    else -> bundle.putString(key, value.toString().take(100))
                }
            }
            FirebaseAnalytics.getInstance(context.applicationContext).logEvent(name, bundle)
        } catch (e: IllegalStateException) {
            Log.w("Events", "Firebase is not ready, dropped $name", e)
        }
    }
}
