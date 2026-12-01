package com.example.motivational.qoutes.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.motivational.qoutes.utils.UtilSharedPerefs
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * Google's consent message (UMP) comes first. MobileAds starts, and ads load, only when
 * ConsentInformation.canRequestAds() is true.
 *
 * Ads are wanted only when the "isPurchased" flag is false. That flag defaults to true and
 * nothing sets it, so today no consent message is shown and no ad is ever requested.
 */
object AdConsent {
    private const val TAG = "AdConsent"

    /**
     * Test phones, so their requests get test ads and never count as real traffic. AdMob prints
     * a phone's hashed id in logcat ("setTestDeviceIds") the first time this app requests an ad.
     *
     * The one entry was copied from Verso (ResumeBuilder), where it was logged on the owner's
     * Galaxy Note20 Ultra. AdMob hashes ANDROID_ID, which differs per app signing key, so it
     * probably does NOT cover this app. Add this app's own id from logcat, or register the phone
     * in AdMob > Settings > Test devices, which covers every app on the account.
     */
    private val TEST_DEVICE_IDS = listOf(
        "8EAF04594BDA64ED97924287FE7449A9", // Note20 Ultra under Verso's signing key
    )

    private var requested = false
    private var initialised = false

    /** False when the purchased flag turns ads off; then nothing below runs. */
    fun adsWanted(context: Context): Boolean = !UtilSharedPerefs.getPurchasedStatus(context)

    /** True only when ads are wanted, consent allows them and MobileAds was started. */
    fun canRequestAds(context: Context): Boolean =
        initialised && adsWanted(context) &&
                UserMessagingPlatform.getConsentInformation(context).canRequestAds()

    /** Whether the app must offer "Privacy choices" (Google's consent form again). */
    fun privacyOptionsRequired(context: Context): Boolean =
        adsWanted(context) &&
                UserMessagingPlatform.getConsentInformation(context).privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    /**
     * Asks for consent where the law needs it, then starts MobileAds. [onReady] runs once, on the
     * main thread, with whether ads may load now.
     */
    fun gather(activity: Activity, onReady: (Boolean) -> Unit) {
        val appContext = activity.applicationContext
        if (!adsWanted(appContext)) {
            onReady(false)
            return
        }
        val info = UserMessagingPlatform.getConsentInformation(activity)
        var answered = false
        fun answer() {
            if (answered) return
            answered = true
            if (info.canRequestAds()) initialise(appContext)
            onReady(canRequestAds(appContext))
        }
        val firstRequest = !requested
        if (firstRequest) {
            requested = true
            info.requestConsentInfoUpdate(
                activity,
                ConsentRequestParameters.Builder().build(),
                {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                        if (error != null) Log.w(TAG, "Consent form: ${error.message}")
                        answer()
                    }
                },
                { error ->
                    Log.w(TAG, "Consent update failed: ${error.message}")
                    answer()
                }
            )
        }
        // Consent from an earlier session is enough to start at once. A later caller (the
        // request is already under way) gets the current state straight away.
        if (info.canRequestAds() || !firstRequest) answer()
    }

    /** Google's consent form again, from "Privacy choices". */
    fun showPrivacyOptions(activity: Activity, onDone: () -> Unit) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) Log.w(TAG, "Privacy options: ${error.message}")
            onDone()
        }
    }

    private fun initialise(context: Context) {
        if (initialised) return
        initialised = true
        MobileAds.setRequestConfiguration(
            RequestConfiguration.Builder().setTestDeviceIds(TEST_DEVICE_IDS).build()
        )
        MobileAds.initialize(context) {}
    }
}
