package com.example.motivational.qoutes

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.utils.Prefs
import com.example.motivational.qoutes.widget.QuoteWidget
import com.example.motivational.qoutes.widget.QuoteWidgets
import com.example.motivational.qoutes.widget.WidgetWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val manager = AppWidgetManager.getInstance(context)
    private val repository = QuoteRepository.get(context)
    private val prefs = Prefs.get(context)

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context, Configuration.Builder().setExecutor(SynchronousExecutor()).build()
        )
        prefs.widgetDay = 0
        prefs.widgetStep = 0
        runBlocking { repository.favourites().forEach { repository.setFavourite(it, false) } }
    }

    private fun addWidget(): Int = shadowOf(manager).createWidget(QuoteWidget::class.java, R.layout.widget_quote)

    /** The launcher of these tests takes the small layout, where the author follows the words. */
    private fun shown(id: Int) =
        shadowOf(manager).getViewFor(id).findViewById<TextView>(R.id.widgetQuote).text.toString().split("\n— ")

    private fun text(id: Int) = shown(id).first()

    private fun today() = runBlocking { repository.today() }

    private fun jobs() = WorkManager.getInstance(context).getWorkInfosForUniqueWork("quote_widget").get()
        .filter { !it.state.isFinished }

    @Test
    fun `it shows the quote of the first reminder`() = runBlocking {
        val id = addWidget()
        QuoteWidgets.refresh(context)
        assertEquals(today().first().text, text(id))
        assertEquals(today().first().author, shown(id)[1])
    }

    @Test
    fun `next goes through today's quotes and starts over tomorrow`() = runBlocking {
        val id = addWidget()
        val quotes = today()
        for (step in 1..7) {
            QuoteWidgets.next(context)
            assertEquals(quotes[step % 6].text, text(id))
        }
        prefs.widgetDay -= 1
        QuoteWidgets.refresh(context)
        assertEquals(quotes[0].text, text(id))
    }

    @Test
    fun `saving from the widget saves, and again takes it back`() = runBlocking {
        addWidget()
        val quote = today().first()
        QuoteWidgets.toggleSaved(context, quote.id)
        assertEquals(setOf(quote.id), repository.favouriteIds())
        QuoteWidgets.toggleSaved(context, quote.id)
        assertTrue(repository.favouriteIds().isEmpty())
        QuoteWidgets.toggleSaved(context, 1L) // no longer exists
        assertTrue(repository.favouriteIds().isEmpty())
    }

    @Test
    fun `without a widget nothing happens`() = runBlocking {
        QuoteWidgets.refresh(context)
        assertEquals(0, QuoteWidgets.count(context))
    }

    @Test
    fun `the first widget books midnight and the last one cancels it`() {
        val widget = QuoteWidget()
        widget.onEnabled(context)
        val at = Instant.ofEpochMilli(jobs().single().nextScheduleTimeMillis)
        assertEquals(LocalTime.of(0, 1), at.atZone(ZoneId.systemDefault()).toLocalTime())
        assertTrue(at.isAfter(Instant.now()))
        widget.onDisabled(context)
        assertTrue(jobs().isEmpty())
    }

    @Test
    fun `updates never add a second job or move the first`() {
        val widget = QuoteWidget()
        widget.onEnabled(context)
        val job = jobs().single()
        repeat(3) { WidgetWorker.schedule(context, androidx.work.ExistingPeriodicWorkPolicy.KEEP) }
        assertEquals(job.id, jobs().single().id)
        assertEquals(job.nextScheduleTimeMillis, jobs().single().nextScheduleTimeMillis)
    }

    @Test
    fun `the midnight job refreshes and books the next night`() = runBlocking {
        val id = addWidget()
        TestListenableWorkerBuilder<WidgetWorker>(context).build().doWork()
        assertEquals(today().first().text, text(id))
        assertEquals(1, jobs().size)
    }

    @Test
    fun `its buttons reach the widget`() {
        val info = context.packageManager.queryBroadcastReceivers(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(context.packageName), 0
        )
        assertEquals(QuoteWidget::class.java.name, info.single().activityInfo.name)
        assertTrue(!info.single().activityInfo.exported)
    }

    private val sample = Quote(
        1, 99, "Nothing great was ever achieved without enthusiasm.", "Ralph Waldo Emerson", "", "success", 0.0, 0, 0
    )

    private fun draw(quote: Quote, saved: Boolean, background: Int, options: Bundle, widthDp: Int, heightDp: Int): View {
        val views = QuoteWidgets.viewsFor(context, quote, saved, background, options)
        val frame = FrameLayout(context)
        val view = views.apply(context, frame)
        frame.addView(view)
        val d = context.resources.displayMetrics.density
        frame.measure(
            View.MeasureSpec.makeMeasureSpec((widthDp * d).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((heightDp * d).toInt(), View.MeasureSpec.EXACTLY)
        )
        frame.layout(0, 0, frame.measuredWidth, frame.measuredHeight)
        return frame
    }

    private fun View.save(name: String): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    @Test
    fun `small spaces get the words only`() {
        fun options(width: Int, height: Int) = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
        }
        val full = draw(sample, false, R.drawable.bg_widget_0, options(320, 140), 320, 140)
        assertNotNull(full.findViewById<View>(R.id.widgetShare))
        full.save("widget_full")
        val small = draw(sample, false, R.drawable.bg_widget_1, options(160, 80), 160, 80)
        assertNull(small.findViewById<View>(R.id.widgetShare))
        small.save("widget_small")
        assertNotNull("unknown size", draw(sample, true, R.drawable.bg_widget_2, Bundle(), 320, 140).findViewById<View>(R.id.widgetShare))
    }

    /** Every quote of the daily pool, in the smallest sizes the two layouts are used at. */
    @Test
    fun `the whole quote is visible`() {
        val start = java.time.LocalDate.of(2026, 1, 1)
        val pool = runBlocking { (0L until 75L).flatMap { repository.today(start.plusDays(it)) } }.distinctBy { it.id }
        assertEquals(448, pool.size)
        fun cut(width: Int, height: Int) = pool.filter { quote ->
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
            }
            val words = draw(quote, false, R.drawable.bg_widget_0, options, width, height)
                .findViewById<TextView>(R.id.widgetQuote)
            words.layout.height > words.height
        }
        for ((width, height) in listOf(340 to 160, 250 to 130, 200 to 130, 250 to 110, 160 to 110)) {
            assertEquals("$width x $height", emptyList<String>(), cut(width, height).map { it.text })
        }
        // At its very smallest the longest few run over the edge rather than become unreadable.
        assertTrue("${cut(160, 80).size}", cut(160, 80).size < 100)
    }

    @Test
    fun `a quote without an author leaves the line empty`() {
        val view = draw(sample.copy(author = ""), true, R.drawable.bg_widget_3, Bundle(), 320, 140)
        assertEquals("", view.findViewById<TextView>(R.id.widgetAuthor).text.toString())
        view.save("widget_no_author")
    }

    /** Source of res/drawable-nodpi/widget_preview.png; copy it over by hand after a design change. */
    @Test
    fun `draw the picture for the widget list`() {
        draw(sample, false, R.drawable.bg_widget_0, Bundle(), 320, 150).save("widget_preview")
    }
}
