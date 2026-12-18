package com.example.motivational.qoutes.utils

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import com.example.motivational.qoutes.R

class OnboardingPage(
    @StringRes val title: Int,
    @StringRes val body: Int,
    @StringRes val sample: Int,
    val backgrounds: IntArray,
    val isReminder: Boolean = false
)

object Onboarding {
    fun shouldShow(done: Boolean, firstInstallTime: Long, lastUpdateTime: Long): Boolean =
        !done && firstInstallTime == lastUpdateTime

    fun shouldShow(context: Context): Boolean {
        val done = UtilSharedPerefs.getOnboardingDone(context)
        return try {
            val info = packageInfo(context)
            shouldShow(done, info.firstInstallTime, info.lastUpdateTime)
        } catch (e: PackageManager.NameNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    private fun packageInfo(context: Context): PackageInfo {
        val manager = context.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            // The only form below Android 13; the replacement above does not exist there.
            @Suppress("DEPRECATION")
            manager.getPackageInfo(context.packageName, 0)
        }
    }

    fun pages(seasonOn: Boolean): List<OnboardingPage> {
        val wallpapers = UtilLists.wallpapers
        val welcome = if (seasonOn) {
            OnboardingPage(
                R.string.onboarding_season_title, R.string.onboarding_season_body,
                R.string.onboarding_season_sample, intArrayOf(Season.background(0))
            )
        } else {
            OnboardingPage(
                R.string.onboarding_quotes_title, R.string.onboarding_quotes_body,
                R.string.onboarding_quotes_sample, intArrayOf(wallpapers[0])
            )
        }
        val picture = if (seasonOn) {
            OnboardingPage(
                R.string.onboarding_picture_title, R.string.onboarding_picture_body,
                R.string.onboarding_picture_sample, IntArray(Season.backgrounds.size) { Season.background(9 + it) }
            )
        } else {
            OnboardingPage(
                R.string.onboarding_wallpaper_title, R.string.onboarding_wallpaper_body,
                R.string.onboarding_wallpaper_sample, wallpapers.copyOfRange(0, 8)
            )
        }
        val reminder = OnboardingPage(
            R.string.onboarding_reminder_title, R.string.onboarding_reminder_body,
            R.string.onboarding_reminder_sample, intArrayOf(wallpapers[1]), isReminder = true
        )
        return listOf(welcome, picture, reminder)
    }
}
