package com.example.motivational.qoutes.utils

/**
 * Title and channel of a quote notification.
 *
 * Some quotes have an empty category. An empty title crashed the old `substring(0, 1)`, and
 * Android refuses a notification channel whose id is empty, so both get a fallback here.
 */
object QuoteNotificationText {

    /** Channel for quotes that have no category. */
    const val FALLBACK_CHANNEL_ID = "quotes"

    /** The category with its first letter in upper case, or [fallback] when there is no category. */
    fun title(category: String?, fallback: String): String =
        if (category.isNullOrBlank()) fallback else category.replaceFirstChar { it.uppercase() }

    /** The category itself, as before, or [FALLBACK_CHANNEL_ID] when there is no category. */
    fun channelId(category: String?): String =
        if (category.isNullOrBlank()) FALLBACK_CHANNEL_ID else category
}
