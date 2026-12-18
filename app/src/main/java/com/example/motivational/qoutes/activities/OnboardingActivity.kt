package com.example.motivational.qoutes.activities

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.viewpager2.widget.ViewPager2
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.adapters.OnboardingPagerAdapter
import com.example.motivational.qoutes.databinding.ActivityOnboardingBinding
import com.example.motivational.qoutes.utils.Onboarding
import com.example.motivational.qoutes.utils.Season
import com.example.motivational.qoutes.utils.SystemBars
import com.example.motivational.qoutes.utils.UtilSharedPerefs
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.ktx.Firebase
import java.time.LocalDate
import kotlin.math.roundToInt

class OnboardingActivity : AppCompatActivity() {
    private lateinit var binding: ActivityOnboardingBinding
    private lateinit var adapter: OnboardingPagerAdapter
    private val pages = Onboarding.pages(Season.isOn(LocalDate.now()))
    private var lastLoggedPage = -1
    private var leaving = false
    private var asking = false

    // Whatever the answer, the onboarding ends: the daily quote simply stays off when it is refused.
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            Firebase.analytics.logEvent(
                "onboarding_permission", bundleOf("granted" to if (granted) "yes" else "no")
            )
            finishOnboarding()
        }

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            binding.pager.setCurrentItem(binding.pager.currentItem - 1, true)
        }
    }

    private val pageChange = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) = showPage(position)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBars.padToBars(binding.controls)

        if (savedInstanceState == null) Firebase.analytics.logEvent("onboarding_start", null)
        lastLoggedPage = savedInstanceState?.getInt("lastLoggedPage", -1) ?: -1
        adapter = OnboardingPagerAdapter(pages)
        binding.pager.adapter = adapter
        onBackPressedDispatcher.addCallback(this, back)

        val density = resources.displayMetrics.density
        val size = (8 * density).roundToInt()
        for (index in pages.indices) {
            val dot = View(this)
            dot.setBackgroundResource(R.drawable.bg_onboarding_dot)
            val params = LinearLayout.LayoutParams(size, size)
            if (index > 0) params.marginStart = (6 * density).roundToInt()
            binding.dots.addView(dot, params)
        }

        binding.btnPrimary.setOnClickListener {
            if (binding.pager.scrollState != ViewPager2.SCROLL_STATE_IDLE) return@setOnClickListener
            val position = binding.pager.currentItem
            if (pages[position].isReminder) onReminderChoice(true)
            else binding.pager.setCurrentItem(position + 1, true)
        }
        binding.btnSecondary.setOnClickListener { onReminderChoice(false) }
        binding.btnSkip.setOnClickListener {
            if (leaving) return@setOnClickListener
            Firebase.analytics.logEvent("onboarding_skip", bundleOf("page" to binding.pager.currentItem + 1))
            finishOnboarding()
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        // The pager has restored its own position before we display or log a page.
        binding.pager.registerOnPageChangeCallback(pageChange)
        showPage(binding.pager.currentItem)
    }

    private fun showPage(position: Int) {
        adapter.selectPage(position)
        val reminder = pages[position].isReminder
        binding.btnSkip.visibility = if (reminder) View.INVISIBLE else View.VISIBLE
        binding.btnSecondary.visibility = if (reminder) View.VISIBLE else View.INVISIBLE
        binding.btnPrimary.setText(if (reminder) R.string.onboarding_turn_on else R.string.onboarding_next)
        back.isEnabled = position > 0
        for (index in pages.indices) binding.dots.getChildAt(index).isSelected = index == position
        if (lastLoggedPage != position) {
            Firebase.analytics.logEvent("onboarding_page", bundleOf("page" to position + 1))
            lastLoggedPage = position
        }
    }

    private fun onReminderChoice(allow: Boolean) {
        if (leaving || asking) return
        UtilSharedPerefs.setNotificationAsked(this, true)
        UtilSharedPerefs.setRemindersDeclined(this, !allow)
        Firebase.analytics.logEvent("onboarding_reminder", bundleOf("choice" to if (allow) "on" else "later"))
        if (allow && needsNotificationPermission()) {
            asking = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            finishOnboarding()
        }
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    private fun finishOnboarding() {
        if (leaving) return
        leaving = true
        UtilSharedPerefs.setOnboardingDone(this, true)
        Firebase.analytics.logEvent("onboarding_done", null)
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("lastLoggedPage", lastLoggedPage)
    }

    override fun onResume() {
        super.onResume()
        adapter.setResumed(true)
    }

    override fun onPause() {
        adapter.setResumed(false)
        super.onPause()
    }

    override fun onDestroy() {
        adapter.setResumed(false)
        binding.pager.unregisterOnPageChangeCallback(pageChange)
        binding.pager.adapter = null
        super.onDestroy()
    }
}
