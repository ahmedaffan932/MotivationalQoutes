package com.example.motivational.qoutes.activities

import android.Manifest
import android.app.WallpaperManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.work.ExistingPeriodicWorkPolicy
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.databinding.ActivitySettingsBinding
import com.example.motivational.qoutes.databinding.DialogWallpaperBinding
import com.example.motivational.qoutes.databinding.ItemReminderTimeBinding
import com.example.motivational.qoutes.reminders.QuoteNotifier
import com.example.motivational.qoutes.reminders.ReminderScheduler
import com.example.motivational.qoutes.reminders.ReminderTimes
import com.example.motivational.qoutes.reminders.pickTime
import com.example.motivational.qoutes.ui.drawBehindBars
import com.example.motivational.qoutes.ui.padForBars
import com.example.motivational.qoutes.ui.screenSize
import com.example.motivational.qoutes.utils.Events
import com.example.motivational.qoutes.utils.Prefs
import com.example.motivational.qoutes.wallpaper.DailyWallpaper
import kotlinx.coroutines.launch

/** When the daily quote arrives, and whether it becomes the wallpaper. */
class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private val prefs by lazy { Prefs.get(this) }

    private val askPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            setReminders(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindBars()
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForBars(top = true, bottom = true)

        binding.btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.switchReminder.setOnClickListener {
            val on = binding.switchReminder.isChecked
            if (on && Build.VERSION.SDK_INT >= 33 && !QuoteNotifier.canNotify(this)) {
                askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                setReminders(on)
            }
        }
        binding.btnAddTime.setOnClickListener {
            pickTime(this, supportFragmentManager, EVENING) { saveTimes(prefs.reminderTimes + it) }
        }
        binding.wallpaper.isVisible = DailyWallpaper.isPossible(this)
        binding.switchWallpaper.setOnClickListener {
            if (binding.switchWallpaper.isChecked) askWhere() else setWallpaper(false)
        }
        binding.btnSystemSettings.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }
    }

    override fun onResume() {
        super.onResume()
        render() // permission may have changed in system settings
    }

    private fun setReminders(on: Boolean) {
        prefs.remindersOn = on
        prefs.reminderPromptShown = true
        if (on) QuoteNotifier.ensureChannel(this)
        ReminderScheduler.sync(this)
        Events.log(this, if (on) Events.REMINDER_ON else Events.REMINDER_OFF, "from" to "settings")
        render()
    }

    // --- wallpaper ----------------------------------------------------------------------------

    private val places = listOf(
        R.string.wallpaper_home to WallpaperManager.FLAG_SYSTEM,
        R.string.wallpaper_lock to WallpaperManager.FLAG_LOCK,
        R.string.wallpaper_both to (WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK),
    )

    /** It cannot be undone, so it is said before it happens. */
    private fun askWhere() {
        val builder = AlertDialog.Builder(this)
        val view = DialogWallpaperBinding.inflate(LayoutInflater.from(builder.context))
        builder.setTitle(R.string.daily_wallpaper_where)
            .setView(view.root)
            .setNegativeButton(R.string.cancel) { _, _ -> render() }
            .setPositiveButton(R.string.reminder_turn_on) { _, _ ->
                prefs.wallpaperWhere = when (view.places.checkedRadioButtonId) {
                    R.id.lock -> WallpaperManager.FLAG_LOCK
                    R.id.both -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                    else -> WallpaperManager.FLAG_SYSTEM
                }
                setWallpaper(true)
            }
            .setOnCancelListener { render() }
            .show()
    }

    private fun setWallpaper(on: Boolean) {
        val (width, height) = screenSize()
        prefs.screenWidth = minOf(width, height)
        prefs.screenHeight = maxOf(width, height)
        prefs.wallpaperOn = on
        DailyWallpaper.sync(this, ExistingPeriodicWorkPolicy.UPDATE)
        Events.log(this, if (on) Events.WALLPAPER_ON else Events.WALLPAPER_OFF)
        render()
        if (!on) return
        lifecycleScope.launch {
            val done = DailyWallpaper.apply(this@SettingsActivity)
            val message = if (done) R.string.wallpaper_set else R.string.wallpaper_failed
            Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_SHORT).show()
            if (!done) setWallpaper(false)
        }
    }

    private fun renderWallpaper() {
        binding.switchWallpaper.isChecked = prefs.wallpaperOn
        val place = places.firstOrNull { it.second == prefs.wallpaperWhere } ?: places.first()
        binding.wallpaperNote.text = if (prefs.wallpaperOn) getString(R.string.daily_wallpaper_on, getString(place.first))
        else getString(R.string.daily_wallpaper_body)
    }

    private fun saveTimes(times: List<Int>) {
        prefs.reminderTimes = times
        ReminderScheduler.sync(this)
        render()
    }

    private fun render() {
        renderWallpaper()
        val on = prefs.remindersOn
        val times = prefs.reminderTimes
        binding.switchReminder.isChecked = on
        binding.blocked.isVisible = !QuoteNotifier.canNotify(this)
        binding.times.isVisible = on
        binding.btnAddTime.isVisible = on && times.size < ReminderTimes.MAX
        binding.times.removeAllViews()
        times.forEach { minute ->
            val row = ItemReminderTimeBinding.inflate(layoutInflater, binding.times, true)
            val label = ReminderTimes.format(this, minute)
            row.time.text = label
            row.time.setOnClickListener {
                pickTime(this, supportFragmentManager, minute) { saveTimes(times - minute + it) }
            }
            row.remove.isVisible = times.size > 1
            row.remove.contentDescription = getString(R.string.reminder_remove_time, label)
            row.remove.setOnClickListener { saveTimes(times - minute) }
        }
    }

    private companion object {
        const val EVENING = 21 * 60
    }
}
