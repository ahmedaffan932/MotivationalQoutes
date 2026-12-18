package com.example.motivational.qoutes.activities

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import com.example.motivational.qoutes.BuildConfig
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.ads.AdConsent
import com.example.motivational.qoutes.ads.AdmobInterstitialAd
import com.example.motivational.qoutes.ads.AdmobNativeAds
import com.example.motivational.qoutes.ads.Ads
import com.example.motivational.qoutes.ads.LoadAdCallBack
import com.example.motivational.qoutes.database.QuotModel
import com.example.motivational.qoutes.database.QuoteImport
import com.example.motivational.qoutes.utils.Onboarding
import com.example.motivational.qoutes.databinding.ActivitySplashBinding
import com.example.motivational.qoutes.utils.CustomDialog
import com.example.motivational.qoutes.utils.UtilLists
import com.example.motivational.qoutes.utils.Misc
import com.example.motivational.qoutes.utils.NewYearLook
import com.example.motivational.qoutes.utils.Season
import com.example.motivational.qoutes.utils.SystemBars
import com.example.motivational.qoutes.utils.UtilSharedPerefs
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.ktx.Firebase
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.google.gson.Gson
import java.time.LocalDate

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySplashBinding
    private var newYearLookOn = false

    /** The native is shown, failed, or will not be requested: Start need not wait for it. */
    private var isNativeSettled = false
    private var isStartButtonVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // First thing on the first screen: the quotes are imported while the user reads this one.
        QuoteImport.start(this)

        if (savedInstanceState == null) {
            if (UtilSharedPerefs.getIsFirstTime(this)) {
                Firebase.analytics.logEvent("FirstTimeUser", null)
                UtilSharedPerefs.setIsFirstTime(this, false)
            } else {
                Firebase.analytics.logEvent("RetainedUser", null)
            }
        }

        val quotOfSp = UtilSharedPerefs.getQuote(this)
        Log.d(
            "logkey",
            "quotOfSp: $quotOfSp, UtilLists.quoteSplash.size-1: ${UtilLists.quoteSplash.size - 1}"
        )
        binding.splashQuote.text = UtilLists.quoteSplash[quotOfSp]
        binding.imageView.setImageResource(UtilLists.wallSplash[quotOfSp])
        val restoredLook = savedInstanceState?.takeIf { it.containsKey("ny_look") }?.getBoolean("ny_look")
        newYearLookOn = restoredLook ?: NewYearLook.isOn(
            LocalDate.now(), FirebaseRemoteConfig.getInstance().getString("ny_look")
        )
        if (newYearLookOn) {
            val lines = resources.getStringArray(R.array.ny_splash_lines)
            binding.splashQuote.text = lines[quotOfSp % lines.size]
            binding.imageView.setImageResource(Season.background(quotOfSp))
            binding.btnStart.backgroundTintList = ColorStateList.valueOf(getColor(R.color.ny_gold))
            binding.tvStart.setText(R.string.ny_splash_start)
        }
        if (restoredLook == null) {
            Firebase.analytics.logEvent("ny_look", bundleOf("on" to if (newYearLookOn) "yes" else "no"))
        }
        UtilSharedPerefs.setQuote(
            this,
            if (quotOfSp >= UtilLists.quoteSplash.size - 1) 0 else quotOfSp + 1
        )
        SystemBars.hideStatusBar(window)
        // The ad slot and Start stay above the navigation bar (the screen is drawn under it).
        SystemBars.sizeToNavigationBar(binding.navigationBarSpace, sides = binding.root)
        supportActionBar?.hide()
        setupRemoteConfig()

        if (intent.getStringExtra("quote") != null) {
            val myLoader: CustomDialog = Misc.showProgressD(this)

            object : CountDownTimer(3000, 1000) {
                override fun onTick(millisUntilFinished: Long) {
                    // This method is called every second during the countdown
                    // You can update UI or perform any task here if needed
                }

                override fun onFinish() {
                    // This method is called after the countdown finishes
                    myLoader.dismiss()
                    val quoteExtra = intent.getStringExtra("quote")
                    val objQuote = Gson().fromJson(quoteExtra, QuotModel::class.java)
                    Log.d("logKeyQuoteSplash", objQuote.Quote)
                    Firebase.analytics.logEvent("UserFromNotification", null)

//                    val intent = Intent(this@SplashActivity, FullViewActivity::class.java)
//                    intent.putExtra("quote", quoteExtra)
//                    startActivity(intent)
//                    finish()
                }
            }.start()
        } else {
            object : CountDownTimer(6000, 1000) {
                override fun onTick(millisUntilFinished: Long) {
                    // This method is called every second during the countdown
                    // You can update UI or perform any task here if needed
                }

                override fun onFinish() {
                    // This method is called after the countdown finishes
//                    Firebase.analytics.logEvent("UserFromSplash", null)
//                    startActivity(Intent(this@SplashActivity, MainActivity::class.java))
//                    finish()
                }
            }.start()
        }

        // No ads at all (the purchased flag): the ad slot is not drawn, as before.
        if (!AdConsent.adsWanted(this)) {
            binding.nativeAdFrameLayout.visibility = View.GONE
            isNativeSettled = true
        }

        // Start appears once the native is settled (from 3 s on), or after 12 s at the latest.
        // The native's slot has a fixed height, so a native never moves Start.
        object : CountDownTimer(12000, 3000) {
            @SuppressLint("SetTextI18n")
            override fun onTick(p0: Long) {
                if (isNativeSettled && p0 <= 9000) {
                    showStartButton()
                }
            }

            override fun onFinish() {
                showStartButton()
            }
        }.start()

        // Google's consent message first; ads load only when canRequestAds() is true.
        AdConsent.gather(this) { canRequestAds ->
            if (isFinishing || isDestroyed) return@gather
            if (!canRequestAds) {
                // No ad will come: drop the empty slot while Start is not on screen yet.
                if (!isStartButtonVisible) binding.nativeAdFrameLayout.visibility = View.GONE
                isNativeSettled = true
                return@gather
            }
            AdmobNativeAds.loadAdmobNative(this, callBack = object : LoadAdCallBack {
                override fun onLoaded(interstitialAd: InterstitialAd?) {
                    // A native that arrives after Start is on screen is kept for the dashboard.
                    if (isStartButtonVisible || isFinishing || isDestroyed) return
                    val shown = AdmobNativeAds.showNativeAd(
                        this@SplashActivity,
                        Ads.splashNative,
                        binding.nativeAdFrameLayout
                    )
                    // Keep the reserved slot either way.
                    if (!shown) binding.nativeAdFrameLayout.visibility = View.INVISIBLE
                    isNativeSettled = true
                }

                override fun onFailed() {
                    isNativeSettled = true
                }
            })

            // Preloaded for a later natural break (opening a category); never shown here.
            Handler(Looper.getMainLooper()).postDelayed({
                AdmobInterstitialAd.loadInterAdmob(applicationContext)
            }, 1000)
        }

        // No interstitial on Start: the app has just launched and the user has seen no content.
        binding.btnStart.setOnClickListener {
            val screen = if (Onboarding.shouldShow(this)) {
                OnboardingActivity::class.java
            } else {
                MainActivity::class.java
            }
            startActivity(Intent(this, screen))
        }
    }


    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("ny_look", newYearLookOn)
    }

    private fun setupRemoteConfig() {
        val remoteConfig = FirebaseRemoteConfig.getInstance()
        remoteConfig.setConfigSettingsAsync(
            FirebaseRemoteConfigSettings.Builder().setMinimumFetchIntervalInSeconds(1).build()
        )
        remoteConfig.fetchAndActivate().addOnCompleteListener(this) { task ->

            if (task.isSuccessful && !BuildConfig.DEBUG) {
                remoteConfig.activate()
                FirebaseRemoteConfig.getInstance().activate()
                remoteConfig.activate()

                if (BuildConfig.VERSION_NAME == remoteConfig.getString("versionNameToBlockAds")) {
                    Ads.settingIntAm = ""
                    Ads.proMonthlyKey = ""
                    Ads.dashboardIntAm = ""
                    Ads.proLifeTimeKey = ""
                    Ads.proMonthlyPrice = ""
                    Ads.quoteStudioIntAm = ""
                    Ads.backSettingIntAm = ""
                    Ads.proLifeTimePrice = ""
                    Ads.dashboardNativeAm = ""
//                    Ads.quoteStudioNativeAm = ""
                    Ads.backQuoteStudioIntAm = ""
                    Ads.dashboardBannerAm = ""
                    Ads.inBetweenQuotesNativeAm = ""
                    Ads.quoteStudioCollapsingBannerAm = ""
                } else {
                    // Every ad value is clamped (Ads.clamp*): Remote Config can switch a
                    // placement off, never make it riskier than the limits in code.
                    Ads.settingIntAm = Ads.clampSwitch(remoteConfig.getString("settingIntAm"))
                    Ads.proMonthlyKey = remoteConfig.getString("proMonthlyKey").trim()
                    Ads.dashboardIntAm = Ads.clampSwitch(remoteConfig.getString("dashboardIntAm"))
                    Ads.proLifeTimeKey = remoteConfig.getString("proLifeTimeKey").trim()
                    Ads.proMonthlyPrice = remoteConfig.getString("proMonthlyPrice").trim()
                    Ads.quoteStudioIntAm =
                        Ads.clampSwitch(remoteConfig.getString("quoteStudioIntAm"))
                    // Interstitials on Back are gone; these two keys can no longer turn them on.
                    Ads.backSettingIntAm = ""
                    Ads.proLifeTimePrice = remoteConfig.getString("proLifeTimePrice").trim()
                    Ads.dashboardNativeAm =
                        Ads.clampNative(remoteConfig.getString("dashboardNativeAm"))
                    Ads.backQuoteStudioIntAm = ""
                    Ads.quoteStudioNativeAndBannerAm =
                        Ads.clampSwitch(remoteConfig.getString("quoteStudioNativeAndBannerAm"))
                    Ads.dashboardBannerAm =
                        Ads.clampSwitch(remoteConfig.getString("dashboardBannerAm"))
                    Ads.inBetweenQuotesNativeAm =
                        Ads.clampNative(remoteConfig.getString("inBetweenQuotesNativeAm"))
                    Ads.quoteStudioCollapsingBannerAm =
                        Ads.clampSwitch(remoteConfig.getString("quoteStudioCollapsingBannerAm"))
                }
                // Always 0 in this version: no native is drawn between quotes, so Remote Config
                // can no longer insert blank filler pages into the quote pager.
                Ads.inBetweenQuotesNativeAdPosition = Ads.clampInBetweenPosition(
                    remoteConfig.getString("inBetweenQuotesNativeAdPosition")
                )
                Ads.inBetweenQuotesNativeAdStartingIndex = Ads.clampInBetweenStart(
                    remoteConfig.getString("inBetweenQuotesNativeAdStartingIndex")
                )
            }
        }
    }

    private fun showStartButton() {
        if (!isStartButtonVisible) {
            Handler(Looper.getMainLooper()).postDelayed({
                Misc.zoomInView(binding.btnStart, this, 250)
            }, 250)

            binding.tvLoading.visibility = View.INVISIBLE
            binding.animationView.visibility = View.INVISIBLE

            val a: Animation = AnimationUtils.loadAnimation(this, R.anim.zoom_in_logo)
            a.duration = 500

            a.setAnimationListener(object : Animation.AnimationListener {
                override fun onAnimationStart(p0: Animation?) {

                }

                override fun onAnimationEnd(p0: Animation?) {
                }

                override fun onAnimationRepeat(p0: Animation?) {

                }
            })
        }
        isStartButtonVisible = true
    }

}
