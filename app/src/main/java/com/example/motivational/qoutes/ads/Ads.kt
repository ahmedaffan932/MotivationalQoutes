package com.example.motivational.qoutes.ads

import android.app.Activity

object Ads {
    var dashboardBannerAm: String = "am"
    var splashNative: String = "am_small_lctr"
    var quoteStudioCollapsingBannerAm: String = ""

    var proMonthlyPrice = "21.99"
    var proLifeTimePrice = "0.99"
    var inBetweenQuotesNativeAm = "am_small_lctr"
    var inBetweenQuotesNativeAdPosition = 0
    var inBetweenQuotesNativeAdStartingIndex = 2

    var proMonthlyKey = "android.test.purchased"
    var proLifeTimeKey = "android.test.purchased"

    var settingIntAm = "am"
    var quoteStudioIntAm = "am"

    /** Back interstitials are gone; nothing reads these two any more. */
    var backSettingIntAm = ""
    var backQuoteStudioIntAm = ""
    var dashboardIntAm = "am"
    var dashboardNativeAm = "am_small_lctr"
    var quoteStudioNativeAndBannerAm = "am"

    /** The safe native layout: small, with the "Ad" badge. */
    private const val SAFE_NATIVE = "am_small_lctr"

    /** Every n-th quote may be a filler slot; fewer than this many quotes apart is never allowed. */
    private const val MIN_IN_BETWEEN_POSITION = 5
    private const val MAX_IN_BETWEEN_POSITION = 100
    private const val MIN_IN_BETWEEN_START = 2

    /** A Remote Config on/off value: "am" (on) or "" (off). */
    fun clampSwitch(value: String): String = if (value.trim().contains("am")) "am" else ""

    /** A Remote Config native value: only the small layout, or "" (off). */
    fun clampNative(value: String): String = if (value.trim().contains("am")) SAFE_NATIVE else ""

    /** 0 (off), or at least [MIN_IN_BETWEEN_POSITION]. Bad values mean off. */
    fun clampInBetweenPosition(value: String): Int {
        val n = value.trim().toIntOrNull() ?: return 0
        if (n <= 1) return 0
        return n.coerceIn(MIN_IN_BETWEEN_POSITION, MAX_IN_BETWEEN_POSITION)
    }

    /** At least [MIN_IN_BETWEEN_START]. */
    fun clampInBetweenStart(value: String): Int {
        val n = value.trim().toIntOrNull() ?: return MIN_IN_BETWEEN_START
        return n.coerceIn(MIN_IN_BETWEEN_START, MAX_IN_BETWEEN_POSITION)
    }

    /**
     * For a natural break the user started (opening a category). It counts the break and shows
     * the cached interstitial only on every 3rd one, at least 60 s after the last full-screen ad
     * and at most 6 per session ([AdPacing]). [callback]'s onDismiss always runs once, and the
     * next screen opens only after the ad is closed.
     */
    fun showInterstitialAtBreak(
        activity: Activity,
        remoteKey: String,
        callback: InterstitialCallBack
    ) {
        if (remoteKey.contains("am") && AdPacing.onQualifyingAction()) {
            AdmobInterstitialAd.showInterstitial(activity, callback)
        } else {
            callback.onDismiss()
        }
    }

}
