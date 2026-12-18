package com.example.motivational.qoutes.activities

import android.Manifest
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.TextView.OnEditorActionListener
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.GravityCompat
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.adapters.AdapterCategories
import com.example.motivational.qoutes.ads.AdConsent
import com.example.motivational.qoutes.ads.AdmobNativeAds
import com.example.motivational.qoutes.ads.Ads
import com.example.motivational.qoutes.ads.InterstitialCallBack
import com.example.motivational.qoutes.database.Category
import com.example.motivational.qoutes.database.QuotModel
import com.example.motivational.qoutes.database.QuotViewModel
import com.example.motivational.qoutes.database.QuoteImport
import com.example.motivational.qoutes.database.SEASON_CATEGORY
import com.example.motivational.qoutes.databinding.ActivityMainBinding
import com.example.motivational.qoutes.databinding.DialogExitBinding
import com.example.motivational.qoutes.fragments.TrendingFragment
import com.example.motivational.qoutes.interfaces.InterfaceCatClick
import com.example.motivational.qoutes.interfaces.InterfaceUserInterfere
import com.example.motivational.qoutes.utils.AppLinks
import com.example.motivational.qoutes.utils.Countdown
import com.example.motivational.qoutes.utils.CountdownState
import com.example.motivational.qoutes.utils.NotificationScheduler
import com.example.motivational.qoutes.utils.Season
import com.example.motivational.qoutes.utils.SystemBars
import com.example.motivational.qoutes.utils.TapGuard
import com.example.motivational.qoutes.utils.UtilLists
import com.example.motivational.qoutes.utils.UtilSharedPerefs
import com.google.android.material.tabs.TabLayoutMediator
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.ktx.Firebase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import net.yslibrary.android.keyboardvisibilityevent.KeyboardVisibilityEvent
import java.time.LocalDateTime


@AndroidEntryPoint
class MainActivity : AppCompatActivity(), InterfaceUserInterfere {
    private lateinit var binding: ActivityMainBinding
    private lateinit var vMdl: QuotViewModel
    private var arrListTrendingKerosil = ArrayList<QuotModel>()
    // The card is on Home from the first frame in season, so nothing below it moves a moment later;
    // it goes only if the wishes turn out to be missing.
    private var seasonMissing = false
    private var keyboardOpen = false
    private var homeStarted = false
    private val countdownHandler = Handler(Looper.getMainLooper())
    private val countdownTick = Runnable { updateSeasonVisibility() }
    private var kerosilSpinnerHandler: Handler? = null

    /** One category opens per tap; reset when this screen is back in front. */
    private val categoryTap = TapGuard()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // The screen is drawn under the system bars: keep the menu (and its Privacy Choices row),
        // the favourites button and the native ad out from under them.
        // The search keyboard must not cover the last results either, and the menu's panel
        // (inside NavigationView, which uses up the insets) needs the same room, Close included.
        SystemBars.padToBars(binding.mainView, keyboard = true, alsoPad = listOf(binding.navPanel))

        setCategoriesRecyclerView()
        binding.cardSeason.setOnClickListener { openSeason(null) }
        Season.fillGroups(binding.seasonGroups, Season.groups.drop(1), null, ::openSeason)


        // Shown only if a native is ready now, before the first layout: it never appears late
        // and pushes the list down. Its slot has a fixed height.
        AdmobNativeAds.showNativeAd(this, Ads.dashboardNativeAm, binding.adFrameLayout)


        KeyboardVisibilityEvent.setEventListener(
            this
        ) { isOpen ->
            keyboardOpen = isOpen
            binding.clViewPager.visibility = if (isOpen) View.GONE else View.VISIBLE
            updateSeasonVisibility()
        }

        binding.etSearch.setOnEditorActionListener(
            OnEditorActionListener { v, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE || (event?.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_ENTER)
                ) {
                    // Check if no view has focus:
                    val view = this.currentFocus
                    if (view != null) {
                        val imm: InputMethodManager =
                            getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.hideSoftInputFromWindow(view.windowToken, 0)
                    }
                    return@OnEditorActionListener true
                }
                false
            })
        NotificationScheduler.schedule(this)

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {}
            override fun beforeTextChanged(
                s: CharSequence?, start: Int,
                count: Int, after: Int
            ) {
            }

            override fun onTextChanged(
                s: CharSequence?, start: Int,
                before: Int, count: Int
            ) {
                setCategoriesRecyclerView(binding.etSearch.text.toString())
            }
        })


        // Someone who answered on the onboarding's last page is not asked again here.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !UtilSharedPerefs.getNotificationAsked(this@MainActivity) &&
            ContextCompat.checkSelfPermission(
                this@MainActivity,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            UtilSharedPerefs.setNotificationAsked(this@MainActivity, true)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        vMdl = QuotViewModel(application)

        // After a failed import this tries again; otherwise it does nothing.
        QuoteImport.start(this)
        //initialize kerosil list
        // Hidden but in place while the first import runs: the categories below must not jump when
        // the trending quotes arrive.
        if (!QuoteImport.state.value.mainReady) binding.quotesViewPager.visibility = View.INVISIBLE
        lifecycleScope.launch {
            QuoteImport.state.flowWithLifecycle(lifecycle).collect { state ->
                seasonMissing = state.seedReady && vMdl.readByCat(SEASON_CATEGORY).isEmpty()
                // A failed first import: do not leave the reserved trending block blank.
                if (state.failed && !state.mainReady) binding.quotesViewPager.visibility = View.GONE
                updateSeasonVisibility()
            }
        }
        lifecycleScope.launch {
            QuoteImport.state.flowWithLifecycle(lifecycle).first { it.mainReady }
            val trndLst = vMdl.readByCat("")
            arrListTrendingKerosil.addAll(trndLst.take(6))
            binding.quotesViewPager.visibility =
                if (trndLst.isNotEmpty()) View.VISIBLE else View.GONE
            binding.quotesViewPager.adapter = QuotesPagerAdapter(this@MainActivity)
            TabLayoutMediator(
                binding.tabLayoutOnBoardingScreen,
                binding.quotesViewPager
            ) { _, _ -> }.attach()
        }

        binding.btnMenu.setOnClickListener {
            if (binding.drawerLayout.isDrawerVisible(
                    GravityCompat.START
                )
            ) binding.drawerLayout.closeDrawer(GravityCompat.START) else binding.drawerLayout.openDrawer(
                GravityCompat.START
            )
        }

        binding.btnPro.setOnClickListener {
//            startActivity(Intent(this, InAppActivity::class.java))
        }

        binding.btnShare.setOnClickListener {
            binding.drawerLayout.closeDrawers()
            try {
                val shareIntent = Intent(Intent.ACTION_SEND)
                shareIntent.action = Intent.ACTION_SEND
                shareIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                shareIntent.putExtra(
                    Intent.EXTRA_TEXT,
                    "Download " + getString(R.string.app_name) + " now: https://play.google.com/store/apps/details?id=" + packageName
                )
                shareIntent.type = "text/plain"
                startActivity(shareIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        binding.btnPrivacy.setOnClickListener {
            binding.drawerLayout.closeDrawers()
            AppLinks.open(this, AppLinks.PRIVACY_POLICY)
        }

        binding.btnMoreApps.setOnClickListener {
            binding.drawerLayout.closeDrawers()
            AppLinks.open(this, AppLinks.MORE_APPS)
        }

        binding.btnRateUs.setOnClickListener {
            binding.drawerLayout.closeDrawers()
            goToStore()
        }

        binding.btnCloseMenu.setOnClickListener {
            binding.drawerLayout.closeDrawers()
        }

        // Google's consent form again, where the law requires the choice to be offered.
        updatePrivacyChoices()
        binding.btnPrivacyChoices.setOnClickListener {
            binding.drawerLayout.closeDrawers()
            AdConsent.showPrivacyOptions(this) { updatePrivacyChoices() }
        }

        binding.btnFav.setOnClickListener {
            binding.drawerLayout.closeDrawers()
            startActivity(
                Intent(this@MainActivity, FullViewActivity::class.java).putExtra(
                    "cat",
                    "MFAV"
                ).putExtra("pos", 0)
            )
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
        }

        binding.recyclerPopularCats.layoutManager = GridLayoutManager(this, 2)


        //kerosil spinner
        kerosilSpinnerHandler = Handler(mainLooper)
        kerosilSpinnerHandler?.postDelayed(
            object : Runnable {
                override fun run() {
                    // Call your function here
                    kerosilSpinner()
                    // Schedule the next execution after 2 seconds
                    kerosilSpinnerHandler?.postDelayed(this, 6000)
                }
            }, 6000
        )

    }

    override fun onStart() {
        super.onStart()
        homeStarted = true
        // The season ends on a date: look again each time the screen comes back.
        updateSeasonVisibility()
    }

    private fun updateSeasonVisibility() {
        countdownHandler.removeCallbacks(countdownTick)
        val now = LocalDateTime.now()
        val inSeason = Season.isOn(now.toLocalDate())
        val visible = !seasonMissing && !keyboardOpen && inSeason
        binding.cardSeason.visibility = if (visible) View.VISIBLE else View.GONE
        binding.seasonGroupsScroll.visibility = binding.cardSeason.visibility
        if (!homeStarted || !inSeason) return

        val state = Countdown.state(now)
        if (visible) {
            val label = when (state) {
                is CountdownState.Days -> resources.getQuantityString(
                    R.plurals.ny_countdown_days, state.days, state.days
                )
                is CountdownState.Hours -> if (state.hours > 0) {
                    getString(R.string.ny_countdown_hours, state.hours, state.minutes)
                } else {
                    getString(R.string.ny_countdown_minutes, state.minutes)
                }
                CountdownState.Arrived -> getString(R.string.ny_arrived)
            }
            binding.tvSeasonLabel.text = label
            binding.tvSeasonLabel.contentDescription = label
        }
        if (state == CountdownState.Arrived) {
            binding.root.doOnPreDraw {
                if (homeStarted && !binding.adFrameLayout.isShown && !UtilSharedPerefs.getConfettiShown(this)) {
                    binding.confettiView.play()
                    UtilSharedPerefs.setConfettiShown(this, true)
                }
            }
        } else {
            countdownHandler.postDelayed(countdownTick, Countdown.millisToNextChange(now) + 200L)
        }
    }

    override fun onStop() {
        homeStarted = false
        countdownHandler.removeCallbacks(countdownTick)
        super.onStop()
    }

    private fun openSeason(tag: String?) {
        if (!categoryTap.tryEnter()) return
        Firebase.analytics.logEvent("ny_open", bundleOf("group" to (tag ?: "all"), "from" to "home"))
        val intent = Intent(this, FullViewActivity::class.java).putExtra("cat", SEASON_CATEGORY)
        if (tag != null) intent.putExtra("group", tag)
        startActivity(intent)
        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
    }

    override fun onResume() {
        super.onResume()
        categoryTap.reset()
        // The consent answer can arrive after this screen opened.
        updatePrivacyChoices()
    }

    private fun updatePrivacyChoices() {
        binding.btnPrivacyChoices.visibility =
            if (AdConsent.privacyOptionsRequired(this)) View.VISIBLE else View.GONE
    }

    private fun kerosilSpinner() {
        if (binding.quotesViewPager.currentItem >= 5) {
            binding.quotesViewPager.currentItem = 0
        } else {
            binding.quotesViewPager.currentItem += 1
        }
    }

    private inner class QuotesPagerAdapter(fa: FragmentActivity) : FragmentStateAdapter(fa) {
        override fun getItemCount(): Int {
            return arrListTrendingKerosil.size
        }

        override fun createFragment(position: Int): Fragment {
            return TrendingFragment.newInstance(arrListTrendingKerosil[position])
        }
    }

    private fun goToStore() {
        val uri =
            Uri.parse("market://details?id=" + applicationContext.packageName)
        val goToMarket = Intent(Intent.ACTION_VIEW, uri)

        goToMarket.addFlags(
            Intent.FLAG_ACTIVITY_NO_HISTORY or
                    Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        )
        try {
            startActivity(goToMarket)
        } catch (e: ActivityNotFoundException) {
            AppLinks.open(this, "https://play.google.com/store/apps/details?id=$packageName")
        }
    }

    override fun onDestroy() {
        // The timer's callback holds this screen: stop it, or a copy left behind by a rotation keeps running.
        kerosilSpinnerHandler?.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onInterfere() {
        Log.d("logkey", "Interference found")
        resetHandler()
    }


    private fun resetHandler() {
        kerosilSpinnerHandler?.removeCallbacksAndMessages(null)
        kerosilSpinnerHandler?.postDelayed(
            object : Runnable {
                override fun run() {
                    // Call your function here
                    kerosilSpinner()
                    // Schedule the next execution after 2 seconds
                    kerosilSpinnerHandler?.postDelayed(this, 6000)
                }
            }, 6000
        )
    }


    override fun onBackPressed() {
        if (binding.drawerLayout.isDrawerOpen(binding.navView)) {
            binding.drawerLayout.closeDrawers()
        } else {
            val alert = Dialog(this)
            val customLayoutBinding =
                DialogExitBinding.bind(layoutInflater.inflate(R.layout.dialog_exit, null))
            alert.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            alert.requestWindowFeature(Window.FEATURE_NO_TITLE)
            alert.setCancelable(true)
            alert.setCanceledOnTouchOutside(true)
            alert.setContentView(customLayoutBinding.root)
            alert.show()
            customLayoutBinding.btnNotNow.setOnClickListener {
                alert.dismiss()
            }
            customLayoutBinding.btnNo.setOnClickListener {
                alert.dismiss()
            }
            customLayoutBinding.btnYes.setOnClickListener {
                alert.dismiss()
                finishAffinity()
            }
        }
    }

    private fun setCategoriesRecyclerView(search: String = "") {
        val arrCategories = ArrayList<Category>()
        for (i in 0 until UtilLists.cats.size) {
            if (UtilLists.cats[i].contains(search)) {
                arrCategories.add(Category(UtilLists.cats[i], UtilLists.catWallpapers[i]))
            }
        }

        binding.recyclerPopularCats.adapter =
            AdapterCategories(this, arrCategories, object : InterfaceCatClick {
                override fun onClick(catName: String) {
                    // A second tap while the interstitial or the quote screen is opening is
                    // ignored: it would open a quote screen over the ad, then a second one.
                    if (!categoryTap.tryEnter()) return
                    // Opening a category is the natural break for the dashboard interstitial:
                    // every 3rd one at most, 60 s apart, 6 per session (AdPacing).
                    Ads.showInterstitialAtBreak(
                        this@MainActivity,
                        Ads.dashboardIntAm,
                        object : InterstitialCallBack {
                            override fun onDismiss() {
                                startActivity(
                                    Intent(
                                        this@MainActivity,
                                        FullViewActivity::class.java
                                    ).putExtra("cat", catName).putExtra("pos", 0)
                                )
                            }
                        })
                }
            })

    }

}
