package com.example.motivational.qoutes.activities

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.Window
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.commitNow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.databinding.ActivityMainBinding
import com.example.motivational.qoutes.databinding.DialogExitBinding
import com.example.motivational.qoutes.home.SavedFragment
import com.example.motivational.qoutes.home.StreakSheet
import com.example.motivational.qoutes.home.TopicsFragment
import com.example.motivational.qoutes.reader.FeedRequest
import com.example.motivational.qoutes.reader.ReaderFragment
import com.example.motivational.qoutes.reminders.ReminderScheduler
import com.example.motivational.qoutes.reminders.ReminderSheet
import com.example.motivational.qoutes.share.ShareInstall
import com.example.motivational.qoutes.share.ShareLinks
import com.example.motivational.qoutes.start.StartActivity
import com.example.motivational.qoutes.studio.StudioActivity
import com.example.motivational.qoutes.ui.drawBehindBars
import com.example.motivational.qoutes.ui.padForBars
import com.example.motivational.qoutes.utils.Events
import com.example.motivational.qoutes.utils.Prefs
import com.example.motivational.qoutes.utils.ReviewPrompt
import com.example.motivational.qoutes.widget.QuoteWidgets
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

/** Home: the feed, the topics and what was saved. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity(), ReaderFragment.Host {
    private lateinit var binding: ActivityMainBinding
    private val prefs by lazy { Prefs.get(this) }
    private var offer: Job? = null

    private enum class Tab(val id: Int, val create: () -> Fragment) {
        FEED(R.id.tabFeed, ReaderFragment::home),
        TOPICS(R.id.tabTopics, ::TopicsFragment),
        SAVED(R.id.tabSaved, ::SavedFragment),
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindBars()
        super.onCreate(savedInstanceState)
        val firstVisit = savedInstanceState == null
        if (firstVisit) logOpen() // before the feed, which asks whether this is a new install

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // NavigationView consumes the insets itself, so a child of it would never be told about them.
        binding.navView.padForBars(top = true, bottom = true)

        binding.tabs.setOnItemSelectedListener { item ->
            show(Tab.entries.first { it.id == item.itemId })
            true
        }
        if (firstVisit) show(Tab.FEED)
        setUpDrawer()
        setUpBack()
        if (firstVisit) ReminderScheduler.sync(this)
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { QuoteWidgets.refresh(this@MainActivity) }
    }

    override fun onResume() {
        super.onResume()
        offer = lifecycleScope.launch { offerOneThing() }
    }

    override fun onPause() {
        offer?.cancel()
        super.onPause()
    }

    override fun openMenu() = binding.drawerLayout.openDrawer(GravityCompat.START)

    override fun openStreak() = showSheet(StreakSheet.of(recap = false), StreakSheet.TAG)

    private fun show(tab: Tab) {
        supportFragmentManager.commitNow {
            setReorderingAllowed(true)
            for (other in Tab.entries) {
                val fragment = supportFragmentManager.findFragmentByTag(other.name)
                when {
                    other == tab && fragment == null -> add(R.id.tabContent, tab.create(), tab.name)
                    other == tab && fragment != null -> {
                        show(fragment)
                        setMaxLifecycle(fragment, Lifecycle.State.RESUMED)
                    }
                    fragment != null -> {
                        hide(fragment)
                        setMaxLifecycle(fragment, Lifecycle.State.STARTED)
                    }
                }
            }
        }
    }

    /** At most one interruption each time the home screen comes up, the most useful one first. */
    private suspend fun offerOneThing() {
        if (!prefs.referrerHandled) {
            // Someone installed from a shared card: show them the quote they were sent.
            val quoteId = ShareInstall.sharedQuoteId(this)
            if (quoteId != null) {
                startActivity(
                    FullViewActivity.intent(
                        this, FeedRequest(FeedRequest.Kind.SINGLE, quoteId = quoteId), FullViewActivity.SOURCE_INSTALL
                    )
                )
                return
            }
        }
        if (prefs.startPending) {
            startActivity(StartActivity.firstSteps(this))
            return
        }
        delay(OFFER_DELAY_MS)
        if (supportFragmentManager.fragments.any { it is DialogFragment }) return

        val today = LocalDate.now()
        val week = QuoteRepository.get(this).week(today)
        if (today.dayOfWeek == DayOfWeek.SUNDAY && prefs.recapOffered != today.toEpochDay() && week.worthSharing) {
            prefs.recapOffered = today.toEpochDay()
            Events.log(this, Events.RECAP_OPEN, "days" to week.daysRead, "read" to week.read)
            showSheet(StreakSheet.of(recap = true), StreakSheet.TAG)
        } else if (!prefs.remindersOn && !prefs.reminderPromptShown && prefs.quotesOpened >= QUOTES_BEFORE_OFFER) {
            prefs.reminderPromptShown = true
            showSheet(ReminderSheet(), "reminder")
        } else if (ReviewPrompt.isDue(
                prefs.cardsShared, week.streak.current, prefs.reviewAskedAt, System.currentTimeMillis()
            )
        ) {
            ReviewPrompt.ask(this)
        }
    }

    private fun showSheet(sheet: DialogFragment, tag: String) {
        if (supportFragmentManager.findFragmentByTag(tag) == null) sheet.show(supportFragmentManager, tag)
    }

    private fun setUpDrawer() {
        fun row(view: View, action: () -> Unit) = view.setOnClickListener {
            binding.drawerLayout.closeDrawers()
            action()
        }
        row(binding.btnStudio) { startActivity(StudioActivity.intent(this)) }
        row(binding.btnReminder) { startActivity(Intent(this, SettingsActivity::class.java)) }
        row(binding.btnTopics) { startActivity(StartActivity.topicsOnly(this)) }
        row(binding.btnWidget) { QuoteWidgets.offer(this) }
        row(binding.btnRateUs) { view("market://details?id=$packageName", ShareLinks.storePage()) }
        row(binding.btnShare) {
            val text = getString(R.string.share_app_text, getString(R.string.app_name), ShareLinks.storePage())
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                    getString(R.string.share_app)
                )
            )
        }
        row(binding.btnMoreApps) { view(MORE_APPS) }
        row(binding.btnPrivacy) { view(ShareLinks.privacyPage()) }
    }

    private fun setUpBack() {
        onBackPressedDispatcher.addCallback(this) {
            if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                binding.drawerLayout.closeDrawers()
            } else if (binding.tabs.selectedItemId != Tab.FEED.id) {
                binding.tabs.selectedItemId = Tab.FEED.id
            } else {
                confirmExit()
            }
        }
    }

    private fun confirmExit() {
        val dialog = Dialog(this)
        val view = DialogExitBinding.inflate(layoutInflater)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setContentView(view.root)
        view.btnNotNow.setOnClickListener { dialog.dismiss() }
        view.btnNo.setOnClickListener { dialog.dismiss() }
        view.btnYes.setOnClickListener {
            dialog.dismiss()
            finishAffinity()
        }
        dialog.show()
    }

    private fun logOpen() {
        val info = packageManager.getPackageInfo(packageName, 0)
        val updated = info.lastUpdateTime != info.firstInstallTime
        val first = !prefs.firstOpenDone && !updated
        Events.log(this, if (first) Events.FIRST_TIME_USER else Events.RETURNING_USER)
        if (first) prefs.startPending = true
        prefs.firstOpenDone = true
    }

    private fun view(vararg urls: String) {
        for (url in urls) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                return
            } catch (_: ActivityNotFoundException) {
                // Try the next address.
            }
        }
        Toast.makeText(this, R.string.no_app_for_this, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        /** Long enough to see the quote before anything slides over it. */
        const val OFFER_DELAY_MS = 1500L
        const val QUOTES_BEFORE_OFFER = 2
        const val MORE_APPS = "https://play.google.com/store/apps/developer?id=NANO+SOLUTIONS"
    }
}
