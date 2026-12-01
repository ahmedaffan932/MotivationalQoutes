package com.example.motivational.qoutes.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

/**
 * One cached interstitial. It loads only after consent ([AdConsent.canRequestAds]) and shows
 * only through [showInterstitial], which callers reach at a natural break that
 * [AdPacing.onQualifyingAction] allowed.
 */
object AdmobInterstitialAd {
    var interAdmob: InterstitialAd? = null
    var isIntLoading = false

    fun loadInterAdmob(
        context: Context,
        adId: String = AdIds.interstitialAdIdAdMobOne,
        callback: LoadAdCallBack? = null
    ) {
        if (adId == "") {
            return
        }

        if (!AdConsent.canRequestAds(context)) {
            return
        }

        if (isIntLoading || interAdmob != null || !AdPacing.sessionCapLeft()) {
            return
        }

        isIntLoading = true

        val admobRequest = AdRequest.Builder().build()
        InterstitialAd.load(
            context.applicationContext,
            adId,
            admobRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    Log.d("loadAdmob?", adError.message + adError.code)
                    interAdmob = null
                    isIntLoading = false
                    callback?.onFailed()

                }

                override fun onAdLoaded(interstitialAd: InterstitialAd) {
                    Log.d("loadAdmob?", "Ad was loaded.")
                    interAdmob = interstitialAd
                    isIntLoading = false
                    callback?.onLoaded(interstitialAd)
                }
            }
        )
    }

    /**
     * Shows the cached interstitial when consent and the frequency caps allow it, else goes
     * straight on. [callback]'s onDismiss runs exactly once, after the ad is closed.
     */
    fun showInterstitial(activity: Activity, callback: InterstitialCallBack?) {
        val ad = interAdmob
        if (ad == null || !AdConsent.canRequestAds(activity) || !AdPacing.fullScreenAllowed() ||
            !isInFront(activity)
        ) {
            callback?.onDismiss()
            return
        }
        interAdmob = null

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                Log.d("interAdmobShow", "Ad was dismissed.")
                AdPacing.onFullScreenClosed()
                callback?.onDismiss()
                loadInterAdmob(activity)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Log.d("interAdmobShow", "Ad failed to show." + adError.message + adError.code)
                AdPacing.onFullScreenClosed()
                callback?.onDismiss()
            }

            override fun onAdShowedFullScreenContent() {
                Log.d("interAdmobShow", "Ad showed fullscreen content.")
            }
        }
        AdPacing.onFullScreenShown()
        ad.show(activity)
    }

    /**
     * True only while [activity] is in front of the user. A full-screen ad never starts once the
     * user has left the app or the screen is closing; the cached ad then stays for a later break.
     */
    private fun isInFront(activity: Activity): Boolean {
        if (activity.isFinishing || activity.isDestroyed) return false
        val owner = activity as? LifecycleOwner ?: return false
        return owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    }

}
