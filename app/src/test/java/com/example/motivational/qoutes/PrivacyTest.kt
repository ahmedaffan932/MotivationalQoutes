package com.example.motivational.qoutes

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What the Play declarations and the privacy policy promise, read from the merged manifest. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class PrivacyTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `no library brings back advertising or a sensitive permission`() {
        val asked = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        val promised = setOf(
            "android.permission.POST_NOTIFICATIONS", "android.permission.SET_WALLPAPER",
            "android.permission.RECEIVE_BOOT_COMPLETED",
        )
        assertTrue("$asked", asked.containsAll(promised))
        // Everything else has to be one of these; a new name here means new answers in Play Console.
        val plumbing = setOf(
            "android.permission.WRITE_EXTERNAL_STORAGE", // Android 8 and 9 only
            "android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.WAKE_LOCK", "android.permission.FOREGROUND_SERVICE",
            "com.android.vending.BILLING", "com.google.android.c2dm.permission.RECEIVE",
            "com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE",
            "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
        assertEquals(emptySet<String>(), asked - promised - plumbing)
        assertFalse(asked.any { "AD_ID" in it || "ADSERVICES" in it })
    }

    @Test
    fun `analytics never uses the advertising id`() {
        val data = context.packageManager
            .getApplicationInfo(context.packageName, PackageManager.GET_META_DATA).metaData
        assertFalse(data.getBoolean("google_analytics_adid_collection_enabled", true))
        assertFalse(data.getBoolean("google_analytics_default_allow_ad_personalization_signals", true))
        assertFalse(data.containsKey("com.google.android.gms.ads.APPLICATION_ID"))
    }
}
