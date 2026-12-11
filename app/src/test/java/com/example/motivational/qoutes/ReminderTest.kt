package com.example.motivational.qoutes

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.example.motivational.qoutes.activities.MainActivity
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.reminders.ClockChangeReceiver
import com.example.motivational.qoutes.reminders.DailyQuoteWorker
import com.example.motivational.qoutes.reminders.QuoteNotifier
import com.example.motivational.qoutes.reminders.ReminderScheduler
import com.example.motivational.qoutes.share.ShareActivity
import com.example.motivational.qoutes.utils.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ReminderTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val prefs = Prefs.get(context)
    private val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context, Configuration.Builder().setExecutor(SynchronousExecutor()).build()
        )
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun jobs(slot: Int): List<WorkInfo> = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork("daily_quote_$slot").get().filter { !it.state.isFinished }

    private fun WorkInfo.clock(): LocalTime =
        Instant.ofEpochMilli(nextScheduleTimeMillis).atZone(ZoneId.systemDefault()).toLocalTime()

    @Test
    fun `one job per chosen time, aimed at that time`() {
        prefs.remindersOn = true
        prefs.reminderTimes = listOf(21 * 60, 8 * 60)
        ReminderScheduler.sync(context)
        assertEquals(LocalTime.of(8, 0), jobs(0).single().clock())
        assertEquals(LocalTime.of(21, 0), jobs(1).single().clock())
        assertTrue(jobs(2).isEmpty())
    }

    @Test
    fun `changing or stopping reminders replaces the jobs instead of adding more`() {
        prefs.remindersOn = true
        prefs.reminderTimes = listOf(8 * 60, 13 * 60)
        ReminderScheduler.sync(context)
        prefs.reminderTimes = listOf(6 * 60 + 30)
        ReminderScheduler.sync(context)
        assertEquals(LocalTime.of(6, 30), jobs(0).single().clock())
        assertTrue(jobs(1).isEmpty())
        prefs.remindersOn = false
        ClockChangeReceiver().onReceive(context, Intent(Intent.ACTION_TIMEZONE_CHANGED))
        assertTrue(jobs(0).isEmpty())
    }

    private fun run(slot: Int) = runBlocking {
        TestListenableWorkerBuilder<DailyQuoteWorker>(context)
            .setInputData(workDataOf(DailyQuoteWorker.KEY_SLOT to slot)).build().doWork()
    }

    @Test
    fun `the job shows today's quote and books tomorrow`() = runBlocking {
        val now = LocalTime.now()
        prefs.remindersOn = true
        prefs.reminderTimes = listOf(now.hour * 60 + now.minute)
        assertEquals(ListenableWorker.Result.success(), run(0))

        val shown = shadowOf(notifications).allNotifications.single()
        val expected = QuoteRepository.get(context).today().first()
        assertEquals(expected.text, shadowOf(shown).contentText.toString())
        assertEquals(listOf("Share", "Save"), shown.actions.map { it.title.toString() })
        assertEquals(1, jobs(0).size)
        assertTrue(jobs(0).single().nextScheduleTimeMillis > System.currentTimeMillis())
    }

    /** Without this, a Share screen left open would come back with the quote of an earlier notification. */
    @Test
    fun `sharing from outside starts afresh in its own task`() {
        val intent = ShareActivity.outsideIntent(context, 99, "notification")
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
        val info = context.packageManager.getActivityInfo(ComponentName(context, ShareActivity::class.java), 0)
        val main = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        assertTrue("clearing must not close the app itself", info.taskAffinity != main.taskAffinity)
        assertEquals(0, ShareActivity.intent(context, 99, "reader").flags)
    }

    @Test
    fun `nothing is shown when reminders are off or the time has long passed`() {
        prefs.remindersOn = false
        run(0)
        prefs.remindersOn = true
        prefs.reminderTimes = listOf(LocalTime.now().plusHours(12).let { it.hour * 60 + it.minute })
        run(0)
        assertTrue(shadowOf(notifications).allNotifications.isEmpty())
    }

    @Test
    fun `a quote with no author and no topic does not crash the notification`() {
        QuoteNotifier.show(context, Quote(1, 99, "Words", "", "", "", 0.0, 0, 0), 0)
        assertEquals("Daily quote", shadowOf(shadowOf(notifications).allNotifications.single()).contentTitle.toString())
        assertNull(Quote(1, 99, "Words", "", "", "", 0.0, 0, 0).primaryTopic)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `without permission nothing is posted and nothing crashes`() {
        shadowOf(context).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        QuoteNotifier.show(context, Quote(1, 99, "Words", "Me", "", "life", 0.0, 0, 0), 0)
        assertTrue(shadowOf(notifications).allNotifications.isEmpty())
    }

    /** The Mobile Ads SDK strips this permission while manifests are merged, and WorkManager needs it. */
    @Test
    fun `reminders may survive a restart`() {
        val permissions = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertTrue(android.Manifest.permission.RECEIVE_BOOT_COMPLETED in permissions)
        assertTrue("no exact alarms", permissions.none { it.contains("EXACT_ALARM") })
    }

    @Test
    fun `channels left by older versions are removed`() {
        notifications.createNotificationChannel(
            android.app.NotificationChannel("love", "Channel human readable title", NotificationManager.IMPORTANCE_DEFAULT)
        )
        notifications.createNotificationChannel(
            android.app.NotificationChannel("fcm_fallback_notification_channel", "Miscellaneous", NotificationManager.IMPORTANCE_DEFAULT)
        )
        QuoteNotifier.ensureChannel(context)
        assertEquals(
            setOf(QuoteNotifier.CHANNEL, "fcm_fallback_notification_channel"),
            notifications.notificationChannels.map { it.id }.toSet()
        )
    }
}
