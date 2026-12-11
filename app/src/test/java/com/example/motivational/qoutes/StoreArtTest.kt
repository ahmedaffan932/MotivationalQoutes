package com.example.motivational.qoutes

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.motivational.qoutes.activities.MainActivity
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.data.UserDatabase
import com.example.motivational.qoutes.home.StreakSheet
import com.example.motivational.qoutes.reminders.QuoteNotifier
import com.example.motivational.qoutes.share.CardDesigns
import com.example.motivational.qoutes.share.CardMotion
import com.example.motivational.qoutes.share.CardRecap
import com.example.motivational.qoutes.share.CardRenderer
import com.example.motivational.qoutes.share.CardSize
import com.example.motivational.qoutes.share.CardText
import com.example.motivational.qoutes.share.ShareActivity
import com.example.motivational.qoutes.share.ShareViewModel
import com.example.motivational.qoutes.start.StartActivity
import com.example.motivational.qoutes.studio.StudioActivity
import com.example.motivational.qoutes.utils.Prefs
import com.example.motivational.qoutes.widget.QuoteWidgets
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * The pictures that tools/store/build_store.py puts into the Play screenshots and the feature graphic:
 * the real screens, cards and widgets, at full size, with public-domain quotes and no bundled photos.
 * Only runs when asked:
 *
 *     STORE_ART=1 ./gradlew :app:testDebugUnitTest --tests '*StoreArtTest*' --rerun
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class StoreArtTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = Prefs.get(context)
    private val folder = File("build/store").apply { mkdirs() }
    private val name get() = context.getString(R.string.app_name)

    private val enthusiasm = "Nothing great was ever achieved without enthusiasm."
    private val bestDay = "Write it on your heart that every day is the best day in the year."
    private val own = "I don't have to be ready. I only have to begin."
    private val emerson = "Ralph Waldo Emerson"
    private val thoreau = "Henry David Thoreau"

    @Before
    fun setUp() {
        assumeTrue(System.getenv("STORE_ART") != null)
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        prefs.guideSeen = true
        prefs.referrerHandled = true
        prefs.firstOpenDone = true
        prefs.startPending = false
        prefs.reminderPromptShown = true
        prefs.recapOffered = LocalDate.now().toEpochDay()
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun settle(times: Int = 60) = repeat(times) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(20)
    }

    private fun wait(until: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!until() && System.currentTimeMillis() < end) settle(1)
        assertTrue("the screen did not finish loading", until())
    }

    private fun Bitmap.save(file: String) =
        File(folder, "$file.png").outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun View.shoot(file: String, width: Int, height: Int) {
        measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            if (height > 0) View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            else View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        layout(0, 0, width, measuredHeight)
        settle(3)
        val bitmap = Bitmap.createBitmap(width, measuredHeight, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        bitmap.save(file)
    }

    /** Leaves room for a status bar, which the store picture draws itself. */
    private fun AppCompatActivity.screen(file: String) {
        val bars = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 108, 0, 0))
            .build()
        ViewCompat.dispatchApplyWindowInsets(window.decorView, bars)
        window.decorView.shoot(file, 1233, 2673)
    }

    private fun <T : AppCompatActivity> ActivityScenario<T>.show(block: T.() -> Unit) = try {
        onActivity { it.block() }
        Unit
    } finally {
        close()
    }

    @Test
    fun `cards`() {
        val renderer = CardRenderer(context)
        fun card(
            file: String, design: String, quote: String, author: String,
            size: CardSize = CardSize.STORY, recap: CardRecap? = null
        ) = renderer.render(CardText(quote, author, name, recap), CardDesigns.find(design)!!, size).save(file)

        // The wall on the first picture and in the feature graphic.
        card("wall_notebook", "notebook", bestDay, emerson, CardSize.POST)
        card("wall_cobalt", "cobalt", enthusiasm, emerson, CardSize.SQUARE)
        card("wall_stage", "stage", "Always do what you are afraid to do.", emerson, CardSize.POST)
        card("wall_sunny", "sunny", "Every artist was first an amateur.", emerson, CardSize.SQUARE)
        card("wall_gold", "gold", "Our truest life is when we are in dreams awake.", thoreau, CardSize.SQUARE)
        card("wall_mint", "mint", "Peace is always beautiful.", "Walt Whitman", CardSize.POST)
        card("wall_peach", "peach", "Love, and you shall be loved.", emerson, CardSize.SQUARE)

        card("own", "sunny", own, "Maya")
        card(
            "week", "dusk", "We are wiser than we know.", emerson,
            recap = CardRecap(
                context.getString(R.string.my_week), "23 – 26 Nov",
                // The same numbers as on the streak sheet below.
                listOf("4" to R.string.stat_days, "58" to R.string.stat_read, "3" to R.string.stat_saved, "12" to R.string.stat_streak)
                    .map { CardRecap.Stat(it.first, context.getString(it.second)) }
            )
        )
    }

    /** Three moments of the film, put together the way CardVideo does. */
    @Test
    fun `frames of the film`() {
        val size = CardSize.STORY
        val layers = CardRenderer(context).layers(
            CardText("Our truest life is when we are in dreams awake.", thoreau, name), CardDesigns.find("ocean")!!, size
        )
        listOf(0f, 0.35f, 2f).forEachIndexed { i, seconds ->
            val frame = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frame)
            CardRenderer.Layer.entries.zip(layers).forEach { (layer, bitmap) ->
                val pose = CardMotion.pose(layer, seconds)
                canvas.save()
                canvas.translate(0f, pose.lower * size.height)
                canvas.scale(pose.scale, pose.scale, size.width / 2f, size.height / 2f)
                canvas.drawBitmap(bitmap, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (pose.alpha * 255).toInt() })
                canvas.restore()
            }
            frame.save("frame_$i")
        }
    }

    private fun share(file: String, quote: String, design: String, video: Boolean) {
        val id = QuoteIds.idOf(quote)
        ActivityScenario.launch<ShareActivity>(ShareActivity.intent(context, id, "store")).show {
            val preview = findViewById<ImageView>(R.id.preview)
            wait { preview.drawable != null }
            val model = ViewModelProvider(this)[ShareViewModel::class.java]
            model.choose(CardDesigns.find(design)!!)
            findViewById<TabLayout>(R.id.sizes).getTabAt(if (video) 3 else 0)?.select()
            findViewById<RecyclerView>(R.id.designs).adapter?.notifyDataSetChanged()
            settle(150)
            screen(file)
        }
    }

    @Test
    fun `share screens`() {
        share("share", enthusiasm, "sunset", video = false)
        share("video", "Our truest life is when we are in dreams awake.", "ocean", video = true)
    }

    @Test
    fun `first steps`() {
        shadowOf(AppWidgetManager.getInstance(context)).setRequestPinAppWidgetSupported(true)
        ActivityScenario.launch<StartActivity>(StartActivity.firstSteps(context)).show {
            val chips = findViewById<ChipGroup>(R.id.topics)
            val wanted = setOf("motivation", "success", "positive", "affirmations", "confidence", "discipline", "morning")
            for (i in 0 until chips.childCount) (chips.getChildAt(i) as Chip).let { it.isChecked = it.tag in wanted }
            screen("topics")
            findViewById<View>(R.id.btnNext).performClick()
            val times = findViewById<ViewGroup>(R.id.times)
            val sample = findViewById<TextView>(R.id.sampleQuote)
            wait { sample.text != getString(R.string.start_sample_quote) }
            settle(5)
            sample.text = enthusiasm
            findViewById<TextView>(R.id.sampleAuthor).text = emerson
            times.getChildAt(2).findViewById<View>(R.id.on).performClick()
            for (i in 0 until times.childCount) times.getChildAt(i).findViewById<View>(R.id.on).jumpDrawablesToCurrentState()
            screen("times")
        }
    }

    @Test
    fun `writing`() {
        ActivityScenario.launch<StudioActivity>(StudioActivity.intent(context)).show {
            findViewById<TextView>(R.id.words).text = own
            findViewById<TextView>(R.id.words).isCursorVisible = false
            findViewById<TextView>(R.id.author).text = "Maya"
            screen("studio")
        }
    }

    @Test
    fun `the streak`() {
        val today = LocalDate.now().toEpochDay()
        val habits = UserDatabase.get(context).habits()
        runBlocking {
            val monday = LocalDate.now().dayOfWeek.value - 1L
            // 58 with the quote that opening the app shows.
            for (back in 0L..11L) {
                val read = if (back <= monday) (57 / (monday + 1)).toInt() + (if (back == 0L) (57 % (monday + 1)).toInt() else 0) else 14
                habits.count(today - back, read = read, saved = if (back == 0L) 3 else 0, shared = if (back == 0L) 2 else 0)
            }
        }
        ActivityScenario.launch(MainActivity::class.java).show {
            settle(20)
            val sheet = StreakSheet.of(recap = false)
            sheet.show(supportFragmentManager, StreakSheet.TAG)
            settle(20)
            wait { sheet.requireView().findViewById<ViewGroup>(R.id.days).childCount == 7 }
            val view = (sheet as DialogFragment).requireView()
            val read = (0 until view.findViewById<ViewGroup>(R.id.stats).childCount).map {
                view.findViewById<ViewGroup>(R.id.stats).getChildAt(it).findViewById<TextView>(R.id.value).text.toString()
            }
            println("streak sheet: $read")
            view.shoot("streak", 1233, 0)
        }
    }

    @Test
    fun `widgets and the notification`() {
        val quotes = listOf(
            enthusiasm to emerson,
            "Our truest life is when we are in dreams awake." to thoreau,
            "Love, and you shall be loved." to emerson,
            "Peace is always beautiful." to "Walt Whitman",
        )
        val backgrounds = listOf(
            R.drawable.bg_widget_0, R.drawable.bg_widget_1, R.drawable.bg_widget_2, R.drawable.bg_widget_3
        )
        quotes.forEachIndexed { i, (text, author) ->
            val quote = Quote(1, 99, text, author, "", "success", 0.0, 0, 0)
            val frame = FrameLayout(context)
            frame.addView(QuoteWidgets.viewsFor(context, quote, i == 1, backgrounds[i], Bundle()).apply(context, frame))
            frame.shoot("widget_$i", 340 * 3, 150 * 3)
        }

        val change = "Things do not change; we change."
        QuoteNotifier.show(context, Quote(1, QuoteIds.idOf(change), change, thoreau, "", "change", 0.0, 0, 0), 0)
        val manager = context.getSystemService(NotificationManager::class.java)
        val shown = shadowOf(manager).allNotifications.single()
        val big = Notification.Builder.recoverBuilder(context, shown).setShowWhen(false).createBigContentView()
        val frame = FrameLayout(context)
        frame.setBackgroundColor(android.graphics.Color.WHITE)
        frame.addView(big.apply(context, frame))
        frame.shoot("notification", 380 * 3, 0)
    }
}
