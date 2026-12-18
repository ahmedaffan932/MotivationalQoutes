package com.example.motivational.qoutes.activities

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.bundleOf
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.databinding.ActivitySettingsBinding
import com.example.motivational.qoutes.utils.AppLinks
import com.example.motivational.qoutes.utils.NotificationScheduler
import com.example.motivational.qoutes.utils.SystemBars
import com.example.motivational.qoutes.utils.UtilSharedPerefs
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.ktx.Firebase

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) scheduleAndLogDailyQuote(true) else showDailyQuoteChecked(false)
        }
    private val notificationSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (dailyQuoteEnabled()) scheduleAndLogDailyQuote(true)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding= ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Keep the Back button and the title out from under the status bar.
        SystemBars.padToBars(binding.root)

        binding.rowDailyQuote.setOnClickListener { binding.switchDailyQuote.toggle() }
        binding.btnBack.setOnClickListener {
            onBackPressed()
        }

        binding.btnShare.setOnClickListener {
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
            AppLinks.open(this, AppLinks.PRIVACY_POLICY)
        }

        binding.btnMoreApps.setOnClickListener {
            AppLinks.open(this, AppLinks.MORE_APPS)
        }

        binding.btnRateUs.setOnClickListener {
            goToStore()
        }
    }


    override fun onResume() {
        super.onResume()
        showDailyQuoteChecked(dailyQuoteEnabled())
    }

    private fun dailyQuoteEnabled(): Boolean =
        !UtilSharedPerefs.getRemindersDeclined(this) && NotificationManagerCompat.from(this).areNotificationsEnabled()

    private fun showDailyQuoteChecked(checked: Boolean) {
        binding.switchDailyQuote.setOnCheckedChangeListener(null)
        binding.switchDailyQuote.isChecked = checked
        binding.switchDailyQuote.setOnCheckedChangeListener { _, on -> changeDailyQuote(on) }
    }

    private fun changeDailyQuote(on: Boolean) {
        UtilSharedPerefs.setRemindersDeclined(this, !on)
        if (!on || NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            scheduleAndLogDailyQuote(on)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            (!UtilSharedPerefs.getNotificationAsked(this) ||
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
        ) {
            UtilSharedPerefs.setNotificationAsked(this, true)
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            Toast.makeText(this, R.string.daily_quote_notifications_off, Toast.LENGTH_LONG).show()
            try {
                notificationSettings.launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                })
            } catch (e: ActivityNotFoundException) {
                Log.w("SettingsActivity", "Could not open app notification settings", e)
                showDailyQuoteChecked(false)
            }
        }
    }

    private fun scheduleAndLogDailyQuote(on: Boolean) {
        NotificationScheduler.schedule(this)
        Firebase.analytics.logEvent("settings_daily_quote", bundleOf("on" to (if (on) "yes" else "no")))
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


}
