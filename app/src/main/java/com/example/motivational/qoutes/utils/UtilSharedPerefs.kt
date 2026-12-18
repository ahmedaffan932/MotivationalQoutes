package com.example.motivational.qoutes.utils

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import com.example.motivational.qoutes.R

object UtilSharedPerefs {
    fun sharedPreferencesVar(context: Context): SharedPreferences {
        return context.getSharedPreferences(
            context.resources.getString(R.string.shared_pref_name),
            AppCompatActivity.MODE_PRIVATE
        )
    }

    fun sharedPreferancesEditorVar(context: Context): SharedPreferences.Editor {
        return sharedPreferencesVar(context).edit()
    }


    fun getDate(context: Context): String {
        return sharedPreferencesVar(context).getString("storedDateKey", "") ?: ""
    }

    fun getSeedVersion(context: Context): Int {
        return sharedPreferencesVar(context).getInt("seasonSeedVersion", 0)
    }

    fun setSeedVersion(context: Context, version: Int) {
        sharedPreferancesEditorVar(context).putInt("seasonSeedVersion", version).apply()
    }

    fun getConfettiShown(context: Context): Boolean {
        return sharedPreferencesVar(context).getBoolean("confettiShown2027", false)
    }

    fun setConfettiShown(context: Context, shown: Boolean) {
        sharedPreferancesEditorVar(context).putBoolean("confettiShown2027", shown).apply()
    }

    fun getShareCount(context: Context): Int {
        return sharedPreferencesVar(context).getInt("shareCount", 0)
    }

    fun setShareCount(context: Context, count: Int) {
        sharedPreferancesEditorVar(context).putInt("shareCount", count).apply()
    }

    // Remember "always" across both sides of the New Year season.
    fun getReviewAskedIn(context: Context, period: String): String? {
        return sharedPreferencesVar(context).getString("reviewAskedIn_$period", null)
    }

    fun setReviewAskedIn(context: Context, period: String, askedIn: String? = period) {
        sharedPreferancesEditorVar(context).putString("reviewAskedIn_$period", askedIn).apply()
    }

    fun getCardFrom(context: Context): String {
        return sharedPreferencesVar(context).getString("cardFrom", "") ?: ""
    }

    fun setCardFrom(context: Context, name: String) {
        sharedPreferancesEditorVar(context).putString("cardFrom", name).apply()
    }



    fun setDate(context: Context, date: String) {
        sharedPreferancesEditorVar(context).putString("storedDateKey", date).apply()
    }

    fun getQuote(context: Context): Int {
        return sharedPreferencesVar(context).getInt("storedQuote", 0)
    }

    fun setQuote(context: Context, quote: Int) {
        Log.d("logkey", "quoteIt: $quote")
        sharedPreferancesEditorVar(context).putInt("storedQuote", quote).apply()
    }

    fun setPurchasedStatus(context: Context, b: Boolean) {
        sharedPreferancesEditorVar(context).putBoolean("isPurchased", b).apply()
    }


    fun setIsFirstTime(context: Context, b: Boolean) {
        sharedPreferancesEditorVar(context).putBoolean("isFirstTime", b).apply()
    }

    fun saveNotificationQuote(context: Context, quote: String) {
        sharedPreferancesEditorVar(context).putString("quote", quote).apply()
    }


    fun getPurchasedStatus(context: Context): Boolean {
        return sharedPreferencesVar(context).getBoolean("isPurchased", true)
    }

    fun getIsFirstTime(context: Context): Boolean {
        return sharedPreferencesVar(context).getBoolean("isFirstTime", true)
    }

    fun getOnboardingDone(context: Context): Boolean {
        return sharedPreferencesVar(context).getBoolean("onboardingDone", false)
    }

    fun setOnboardingDone(context: Context, done: Boolean) {
        sharedPreferancesEditorVar(context).putBoolean("onboardingDone", done).apply()
    }

    fun getNotificationAsked(context: Context): Boolean {
        return sharedPreferencesVar(context).getBoolean("notificationAsked", false)
    }

    fun setNotificationAsked(context: Context, asked: Boolean) {
        sharedPreferancesEditorVar(context).putBoolean("notificationAsked", asked).apply()
    }

    fun getDailyAt(context: Context): Long {
        return sharedPreferencesVar(context).getLong("dailyAt", 0L)
    }

    fun setDailyAt(context: Context, at: Long) {
        sharedPreferancesEditorVar(context).putLong("dailyAt", at).apply()
    }

    fun getRemindersDeclined(context: Context): Boolean {
        return sharedPreferencesVar(context).getBoolean("remindersDeclined", false)
    }

    fun setRemindersDeclined(context: Context, declined: Boolean) {
        sharedPreferancesEditorVar(context).putBoolean("remindersDeclined", declined).apply()
    }

    fun setIsFullQuote(context: Context, b: Boolean) {
        sharedPreferancesEditorVar(context).putBoolean("isFullQuote", b).apply()
    }

    fun getIsFullQuote(context: Context): Boolean {
        return sharedPreferencesVar(context).getBoolean("isFullQuote", true)
    }

    fun setIsGuideAllowedToShow(context: Context, b: Boolean) {
        sharedPreferancesEditorVar(context).putBoolean("IsGuideAllowedToShow", b).apply()
    }

    fun getIsGuideAllowedToShow(context: Context): Boolean {
        return sharedPreferencesVar(context).getBoolean("IsGuideAllowedToShow", true)
    }

}
