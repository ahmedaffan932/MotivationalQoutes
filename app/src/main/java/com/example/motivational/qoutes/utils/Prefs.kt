package com.example.motivational.qoutes.utils

import android.content.Context
import android.content.SharedPreferences
import com.example.motivational.qoutes.R
import kotlin.random.Random

/**
 * Small settings. [user] choices travel to a new phone with Auto Backup; [device] facts (what this
 * install has already done) are excluded in backup_rules.xml and data_extraction_rules.xml.
 */
class Prefs private constructor(context: Context) {
    // Keeps the original file name so settings from earlier versions still apply.
    private val user: SharedPreferences = context.getSharedPreferences(
        context.getString(R.string.shared_pref_name), Context.MODE_PRIVATE
    )
    private val device: SharedPreferences =
        context.getSharedPreferences(DEVICE_FILE, Context.MODE_PRIVATE)

    var guideSeen: Boolean
        get() = !user.getBoolean("IsGuideAllowedToShow", true)
        set(value) = user.edit().putBoolean("IsGuideAllowedToShow", !value).apply()

    var remindersOn: Boolean
        get() = user.getBoolean("remindersOn", false)
        set(value) = user.edit().putBoolean("remindersOn", value).apply()

    /** Minutes after midnight, earliest first. */
    var reminderTimes: List<Int>
        get() = user.getString("reminderTimes", null)
            ?.split(',')?.mapNotNull { it.toIntOrNull() }?.filter { it in 0 until 24 * 60 }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(DEFAULT_REMINDER)
        set(value) = user.edit()
            .putString("reminderTimes", value.distinct().sorted().joinToString(",")).apply()

    /** Topic slugs for the home feed. Empty until someone has chosen. */
    var topics: List<String>
        get() = user.getString("topics", "").orEmpty().split(',').filter { it.isNotEmpty() }
        set(value) = user.edit().putString("topics", value.joinToString(",")).apply()

    /** Share targets, most recently used first. */
    var recentShareTargets: List<String>
        get() = user.getString("recentShareTargets", "").orEmpty().split(',').filter { it.isNotEmpty() }
        set(value) = user.edit().putString("recentShareTargets", value.joinToString(",")).apply()

    var wallpaperOn: Boolean
        get() = device.getBoolean("wallpaperOn", false)
        set(value) = device.edit().putBoolean("wallpaperOn", value).apply()

    /** WallpaperManager.FLAG_SYSTEM, FLAG_LOCK or both. */
    var wallpaperWhere: Int
        get() = device.getInt("wallpaperWhere", 1)
        set(value) = device.edit().putInt("wallpaperWhere", value).apply()

    /** In pixels, upright. The job that draws the wallpaper has no window to ask. */
    var screenWidth: Int
        get() = device.getInt("screenWidth", 1080)
        set(value) = device.edit().putInt("screenWidth", value).apply()

    var screenHeight: Int
        get() = device.getInt("screenHeight", 2400)
        set(value) = device.edit().putInt("screenHeight", value).apply()

    /** The name last put under someone's own words. */
    var studioName: String
        get() = user.getString("studioName", "").orEmpty()
        set(value) = user.edit().putString("studioName", value).apply()

    var lastDesign: String?
        get() = user.getString("lastDesign", null)
        set(value) = user.edit().putString("lastDesign", value).apply()

    var firstOpenDone: Boolean
        get() = device.getBoolean("firstOpenDone", false)
        set(value) = device.edit().putBoolean("firstOpenDone", value).apply()

    /** A new install that has not been through the three first steps yet. */
    var startPending: Boolean
        get() = device.getBoolean("startPending", false)
        set(value) = device.edit().putBoolean("startPending", value).apply()

    /** The Sunday whose recap was offered, as days since 1970. */
    var recapOffered: Long
        get() = device.getLong("recapOffered", 0L)
        set(value) = device.edit().putLong("recapOffered", value).apply()

    /** Cards sent to another app; only used to time the rating request. */
    var cardsShared: Int
        get() = device.getInt("cardsShared", 0)
        set(value) = device.edit().putInt("cardsShared", value.coerceAtMost(1000)).apply()

    /** When Google Play was last asked to show its rating dialog, 0 for never. */
    var reviewAskedAt: Long
        get() = device.getLong("reviewAskedAt", 0L)
        set(value) = device.edit().putLong("reviewAskedAt", value).apply()

    /** How many times "next" was tapped on the widget on [widgetDay]. */
    var widgetStep: Int
        get() = device.getInt("widgetStep", 0)
        set(value) = device.edit().putInt("widgetStep", value).apply()

    var widgetDay: Long
        get() = device.getLong("widgetDay", 0L)
        set(value) = device.edit().putLong("widgetDay", value).apply()

    var reminderPromptShown: Boolean
        get() = device.getBoolean("reminderPromptShown", false)
        set(value) = device.edit().putBoolean("reminderPromptShown", value).apply()

    var referrerHandled: Boolean
        get() = device.getBoolean("referrerHandled", false)
        set(value) = device.edit().putBoolean("referrerHandled", value).apply()

    /** How many quotes have been opened full screen, capped; only used to time the reminder offer. */
    var quotesOpened: Int
        get() = device.getInt("quotesOpened", 0)
        set(value) = device.edit().putInt("quotesOpened", value.coerceAtMost(1000)).apply()

    /** Where this install starts in the daily pool, so two friends do not get the same quote. */
    val dailyOffset: Int
        get() {
            if (!device.contains("dailyOffset")) {
                device.edit().putInt("dailyOffset", Random.nextInt(0, 100_000)).apply()
            }
            return device.getInt("dailyOffset", 0)
        }

    companion object {
        const val DEVICE_FILE = "device_state"
        const val DEFAULT_REMINDER = 8 * 60

        @Volatile
        private var instance: Prefs? = null

        fun get(context: Context): Prefs = instance ?: synchronized(this) {
            instance ?: Prefs(context.applicationContext).also { instance = it }
        }
    }
}
