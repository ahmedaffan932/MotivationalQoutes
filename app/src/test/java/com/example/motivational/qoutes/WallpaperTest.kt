package com.example.motivational.qoutes

import android.app.Application
import android.app.WallpaperManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.motivational.qoutes.share.Background
import com.example.motivational.qoutes.utils.Prefs
import com.example.motivational.qoutes.wallpaper.DailyWallpaper
import com.example.motivational.qoutes.wallpaper.WallpaperWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val prefs = Prefs.get(context)
    private val wallpaper = shadowOf(WallpaperManager.getInstance(context))

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context, Configuration.Builder().setExecutor(SynchronousExecutor()).build()
        )
        prefs.wallpaperOn = false
        prefs.wallpaperWhere = WallpaperManager.FLAG_SYSTEM
        prefs.screenWidth = 540
        prefs.screenHeight = 1160
    }

    private fun jobs() = WorkManager.getInstance(context).getWorkInfosForUniqueWork("daily_wallpaper").get()
        .filter { !it.state.isFinished }

    private fun run() = runBlocking { TestListenableWorkerBuilder<WallpaperWorker>(context).build().doWork() }

    @Test
    fun `it stays off until it is turned on`() {
        DailyWallpaper.sync(context, ExistingPeriodicWorkPolicy.UPDATE)
        assertTrue(jobs().isEmpty())
        run()
        assertNull(wallpaper.getBitmap(WallpaperManager.FLAG_SYSTEM))
        assertTrue(jobs().isEmpty())
    }

    @Test
    fun `it fills the screen where it was asked to, and nowhere else`() = runBlocking {
        assertTrue(DailyWallpaper.apply(context))
        val bitmap = checkNotNull(wallpaper.getBitmap(WallpaperManager.FLAG_SYSTEM))
        assertEquals(540 to 1160, bitmap.width to bitmap.height)
        assertNull("the lock screen was left alone", wallpaper.getBitmap(WallpaperManager.FLAG_LOCK))
    }

    @Test
    fun `it changes just after midnight and books the next night`() {
        prefs.wallpaperOn = true
        DailyWallpaper.sync(context, ExistingPeriodicWorkPolicy.UPDATE)
        val at = Instant.ofEpochMilli(jobs().single().nextScheduleTimeMillis).atZone(ZoneId.systemDefault())
        assertEquals(LocalTime.of(0, 3), at.toLocalTime())
        run()
        assertTrue(wallpaper.getBitmap(WallpaperManager.FLAG_SYSTEM) != null)
        assertEquals(1, jobs().size)
        prefs.wallpaperOn = false
        DailyWallpaper.sync(context, ExistingPeriodicWorkPolicy.UPDATE)
        assertTrue(jobs().isEmpty())
    }

    @Test
    fun `every day has another design and never a photo`() {
        var last = DailyWallpaper.designFor(LocalDate.of(2026, 1, 1))
        for (day in 1L..60L) {
            val next = DailyWallpaper.designFor(LocalDate.of(2026, 1, 1).plusDays(day))
            assertNotEquals(last, next)
            assertTrue(next.background !is Background.Photo)
            last = next
        }
    }
}
