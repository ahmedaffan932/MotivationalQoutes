package com.example.motivational.qoutes.ads

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import com.example.motivational.qoutes.R
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.google.android.material.imageview.ShapeableImageView

/**
 * One cached native ad. It loads only after consent ([AdConsent.canRequestAds]).
 *
 * Every native uses the small layout with a visible "Ad" badge and a CTA that does not look
 * like the app's own buttons, inside a frame whose height the screen reserves up front
 * (@dimen/native_ad_slot_height), so a native never moves anything around it.
 */
object AdmobNativeAds {
    var amInner: NativeAd? = null
    var isNativeAdLoading = false

    @SuppressLint("MissingPermission")
    fun loadAdmobNative(
        context: Context,
        adId: String = AdIds.nativeAdIdAdMobOne,
        callBack: LoadAdCallBack? = null
    ) {
        if (adId == "") {
            return
        }

        if (!AdConsent.canRequestAds(context)) {
            return
        }

        if (isNativeAdLoading || amInner != null) {
            if (amInner != null) callBack?.onLoaded()
            return
        }

        isNativeAdLoading = true
        val adLoader = AdLoader.Builder(
            context.applicationContext,
            adId
        ).forNativeAd { ad: NativeAd ->
            amInner = ad
        }.withAdListener(object : AdListener() {

            override fun onAdFailedToLoad(adError: LoadAdError) {
                isNativeAdLoading = false

                amInner = null
                Log.e("logKey", "Native Ad Failed: " + adError.code + " | " + adError.message)
                callBack?.onFailed()
            }

            override fun onAdLoaded() {
                super.onAdLoaded()
                isNativeAdLoading = false
                Log.e("logKey", "Native Ad Loaded")
                callBack?.onLoaded()
            }
        }).withNativeAdOptions(NativeAdOptions.Builder().build()).build()
        adLoader.loadAd(AdRequest.Builder().build())
    }

    /**
     * Puts the cached native into [amLayout] and returns true, or hides [amLayout] and returns
     * false. The caller reserves [amLayout]'s height before calling this.
     */
    fun showNativeAd(
        context: Context,
        remoteKey: String,
        amLayout: FrameLayout
    ): Boolean {
        val nativeAdToShow = amInner
        if (nativeAdToShow == null || !remoteKey.contains("am") || !AdConsent.canRequestAds(context)) {
            if (nativeAdToShow == null && remoteKey.contains("am")) loadAdmobNative(context)
            amLayout.visibility = View.GONE
            return false
        }
        amInner = null
        amLayout.visibility = View.VISIBLE

        val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE)
                as LayoutInflater

        // Only the small layout: the large ones fill the screen like app content, and the
        // "hctr" ones have a full-width yellow CTA that looks like the app's own buttons.
        val adView = inflater.inflate(R.layout.admob_small_native_ad_lctr, amLayout, false)
                as NativeAdView

        amLayout.removeAllViews()
        amLayout.addView(adView)

        adView.mediaView = adView.findViewById(R.id.ad_media)

        adView.headlineView = adView.findViewById(R.id.ad_headline)
        adView.bodyView = adView.findViewById(R.id.ad_body)
        adView.callToActionView = adView.findViewById(R.id.ad_call_to_action)
        adView.iconView = adView.findViewById(R.id.ad_app_icon)

        (adView.headlineView as TextView).text = nativeAdToShow.headline
        adView.mediaView?.mediaContent = nativeAdToShow.mediaContent

        if (nativeAdToShow.body == null) {
            adView.bodyView?.visibility = View.INVISIBLE
        } else {
            (adView.bodyView as TextView).text = nativeAdToShow.body
        }

        if (nativeAdToShow.callToAction == null) {
            adView.callToActionView?.visibility = View.INVISIBLE
        } else {
            adView.callToActionView?.visibility = View.VISIBLE
            (adView.callToActionView as Button).text = nativeAdToShow.callToAction
        }

        val icon = nativeAdToShow.icon
        if (icon == null) {
            adView.iconView?.visibility = View.GONE
        } else {
            (adView.iconView as ShapeableImageView).setImageDrawable(icon.drawable)
        }

        adView.setNativeAd(nativeAdToShow)

        // The next screen's native.
        loadAdmobNative(context)
        return true
    }
}
