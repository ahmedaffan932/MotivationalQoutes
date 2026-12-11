package com.example.motivational.qoutes

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.viewpager2.widget.ViewPager2
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.motivational.qoutes.activities.FullViewActivity
import com.example.motivational.qoutes.activities.MainActivity
import com.example.motivational.qoutes.activities.SearchActivity
import com.example.motivational.qoutes.activities.SettingsActivity
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.home.CollectionActivity
import com.example.motivational.qoutes.reader.FeedRequest
import com.example.motivational.qoutes.reader.FeedViewModel
import com.example.motivational.qoutes.share.LinkActivity
import com.example.motivational.qoutes.share.ShareActivity
import com.example.motivational.qoutes.start.StartActivity
import com.example.motivational.qoutes.studio.StudioActivity
import com.example.motivational.qoutes.utils.Prefs
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.time.LocalDate

/** Opens each screen with the real app, library and layouts, and saves a picture of it. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = Prefs.get(context)
    private val folder = File("build/screens").apply { mkdirs() }

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        prefs.guideSeen = true
        prefs.referrerHandled = true
        // One process runs every test, so settings have to be put back by hand.
        prefs.remindersOn = false
        prefs.reminderPromptShown = false
        prefs.quotesOpened = 0
        prefs.firstOpenDone = true
        prefs.startPending = false
        prefs.cardsShared = 0
        prefs.topics = emptyList()
        prefs.recapOffered = LocalDate.now().toEpochDay()
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun wait(until: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!until() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("the screen did not finish loading", until())
    }

    private fun AppCompatActivity.picture(name: String) {
        val view = window.decorView
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2673, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, 1233, 2673)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(1233, 2673, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val small = Bitmap.createScaledBitmap(bitmap, 411, 891, true)
        File(folder, "$name.png").outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun DialogFragment.picture(name: String) {
        val view = requireView()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        view.layout(0, 0, 1233, view.measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(1233, view.measuredHeight, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val small = Bitmap.createScaledBitmap(bitmap, 411, bitmap.height / 3, true)
        File(folder, "$name.png").outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun <T : AppCompatActivity> ActivityScenario<T>.show(block: T.() -> Unit) {
        try {
            onActivity { activity -> activity.block() }
        } finally {
            close()
        }
    }

    private fun AppCompatActivity.pager() = findViewById<ViewPager2>(R.id.pager)

    /** Time for the offers, which wait until the quote has been on screen for a moment. */
    private fun passOffers() {
        repeat(60) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(10)
        }
    }

    private fun startedActivity(): String? =
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
            .nextStartedActivity?.component?.className

    @Test
    fun `home is a feed that starts with today and goes on`() {
        ActivityScenario.launch(MainActivity::class.java).show {
            wait { (pager()?.adapter?.itemCount ?: 0) > 30 }
            assertEquals(0, pager().currentItem)
            assertTrue(findViewById<View>(R.id.actions).isVisible)
            picture("home")
            assertNull("nothing covers the first quote", startedActivity())
        }
    }

    @Test
    fun `home fetches more near the end`() {
        ActivityScenario.launch(MainActivity::class.java).show {
            wait { (pager()?.adapter?.itemCount ?: 0) > 30 }
            val first = pager().adapter!!.itemCount
            pager().setCurrentItem(first - 2, false)
            wait { pager().adapter!!.itemCount > first }
            assertEquals("stays where it was", first - 2, pager().currentItem)
        }
    }

    @Test
    fun `reading on the home screen starts a streak`() {
        ActivityScenario.launch(MainActivity::class.java).show {
            wait { findViewById<View>(R.id.streakChip)?.isVisible == true }
            assertTrue(findViewById<TextView>(R.id.streakChip).text.toString().toInt() >= 1)
            findViewById<View>(R.id.streakChip).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val sheet = supportFragmentManager.findFragmentByTag("streak") as DialogFragment
            wait { (sheet.dialog?.findViewById<ViewGroup>(R.id.days)?.childCount ?: 0) == 7 }
            sheet.picture("streak")
        }
    }

    @Test
    fun `a rotation keeps the page`() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            wait { (activity.pager()?.adapter?.itemCount ?: 0) > 30 }
            activity.pager().setCurrentItem(4, false)
            shadowOf(Looper.getMainLooper()).idle()
        }
        scenario.recreate()
        scenario.show {
            wait { (pager()?.adapter?.itemCount ?: 0) > 30 }
            assertEquals(4, pager().currentItem)
        }
    }

    @Test
    fun `tabs switch and back returns to the feed`() {
        ActivityScenario.launch(MainActivity::class.java).show {
            wait { (pager()?.adapter?.itemCount ?: 0) > 30 }
            val tabs = findViewById<BottomNavigationView>(R.id.tabs)
            tabs.selectedItemId = R.id.tabTopics
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue((findViewById<RecyclerView>(R.id.topicList).adapter?.itemCount ?: 0) == 46)
            picture("topics")
            tabs.selectedItemId = R.id.tabSaved
            wait { (findViewById<RecyclerView>(R.id.savedList)?.adapter?.itemCount ?: 0) >= 4 }
            assertEquals(1, supportFragmentManager.fragments.count { it.isVisible })
            onBackPressedDispatcher.onBackPressed()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(R.id.tabFeed, tabs.selectedItemId)
        }
    }

    @Test
    fun `new topics change the feed`() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity -> wait { (activity.pager()?.adapter?.itemCount ?: 0) > 30 } }
        prefs.topics = listOf("kindness")
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        scenario.show {
            val reader = supportFragmentManager.findFragmentByTag("FEED")!!
            val model = ViewModelProvider(reader)[FeedViewModel::class.java]
            wait {
                val quotes = model.quotes.value.orEmpty()
                quotes.size > 30 && quotes.drop(6).all { "kindness" in it.topics.split(' ') }
            }
        }
    }

    @Test
    fun `a new install goes through the first steps once`() {
        prefs.firstOpenDone = false
        ActivityScenario.launch(MainActivity::class.java).show {
            passOffers()
            assertEquals(StartActivity::class.java.name, startedActivity())
            assertTrue(prefs.firstOpenDone)
        }
        ActivityScenario.launch<StartActivity>(StartActivity.firstSteps(context)).show {
            findViewById<View>(R.id.btnSkip).performClick()
            findViewById<View>(R.id.btnSkip).performClick()
            if (!isFinishing) findViewById<View>(R.id.btnSkip).performClick()
            assertTrue(isFinishing)
            assertFalse(prefs.startPending)
            assertFalse(prefs.remindersOn)
        }
    }

    @Test
    fun `the first steps set topics, times and reminders`() {
        shadowOf(AppWidgetManager.getInstance(context)).setRequestPinAppWidgetSupported(true)
        prefs.startPending = true
        ActivityScenario.launch<StartActivity>(StartActivity.firstSteps(context)).show {
            val chips = findViewById<ChipGroup>(R.id.topics)
            assertEquals(45, chips.childCount)
            (chips.getChildAt(0) as Chip).isChecked = true
            (chips.getChildAt(9) as Chip).isChecked = true
            picture("start_topics")
            findViewById<View>(R.id.btnNext).performClick()
            assertEquals(listOf("motivation", "courage"), prefs.topics)

            val times = findViewById<ViewGroup>(R.id.times)
            assertEquals(3, times.childCount)
            times.getChildAt(2).findViewById<View>(R.id.on).performClick()
            wait { findViewById<TextView>(R.id.sampleQuote).text != getString(R.string.start_sample_quote) }
            picture("start_time")
            findViewById<View>(R.id.btnNext).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(prefs.remindersOn)
            assertEquals(listOf(8 * 60, 21 * 60), prefs.reminderTimes)

            assertTrue(findViewById<View>(R.id.stepWidget).isVisible)
            picture("start_widget")
            findViewById<View>(R.id.btnNext).performClick()
            assertFalse("waits for the launcher", isFinishing)
            findViewById<View>(R.id.btnNext).performClick()
            assertTrue(isFinishing)
            assertFalse(prefs.startPending)
            assertTrue(prefs.reminderPromptShown)
        }
        prefs.reminderTimes = listOf(Prefs.DEFAULT_REMINDER)
    }

    @Test
    fun `choosing topics later changes nothing else`() {
        prefs.topics = listOf("hope")
        ActivityScenario.launch<StartActivity>(StartActivity.topicsOnly(context)).show {
            val chips = findViewById<ChipGroup>(R.id.topics)
            val chosen = (0 until chips.childCount).map { chips.getChildAt(it) as Chip }.filter { it.isChecked }
            assertEquals(listOf("hope"), chosen.map { it.tag })
            (chips.getChildAt(0) as Chip).isChecked = true
            findViewById<View>(R.id.btnNext).performClick()
            assertTrue(isFinishing)
            assertEquals(listOf("motivation", "hope"), prefs.topics)
            assertFalse(prefs.reminderPromptShown)
        }
    }

    @Test
    fun `home offers a reminder only after quotes were read`() {
        prefs.quotesOpened = 3
        ActivityScenario.launch(MainActivity::class.java).show {
            passOffers()
            assertEquals(1, supportFragmentManager.fragments.count { it.tag == "reminder" })
            assertTrue(prefs.reminderPromptShown)
        }
    }

    @Test
    fun `home asks nothing while the first quote is being read`() {
        ActivityScenario.launch(MainActivity::class.java).show {
            passOffers()
            assertTrue(supportFragmentManager.fragments.none { it is DialogFragment })
            assertNull(startedActivity())
        }
    }

    @Test
    fun collections() {
        val repository = QuoteRepository.get(context)
        val quotes = runBlocking { repository.byTopic("kindness").take(3) }
        val id = runBlocking {
            repository.createCollection("For the hard days")
                .also { id -> quotes.forEach { repository.file(it, id, inside = true) } }
        }
        ActivityScenario.launch(MainActivity::class.java).show {
            findViewById<BottomNavigationView>(R.id.tabs).selectedItemId = R.id.tabSaved
            wait { (findViewById<RecyclerView>(R.id.savedList)?.adapter?.itemCount ?: 0) >= 5 }
            picture("saved")
        }
        ActivityScenario.launch<CollectionActivity>(CollectionActivity.intent(context, id)).show {
            val list = findViewById<RecyclerView>(R.id.quotes)
            wait { list.adapter?.itemCount == 3 }
            assertEquals("For the hard days", findViewById<TextView>(R.id.heading).text.toString())
            picture("collection")
        }
        ActivityScenario.launch<CollectionActivity>(CollectionActivity.allSaved(context)).show {
            wait { (findViewById<RecyclerView>(R.id.quotes).adapter?.itemCount ?: 0) >= 3 }
            assertFalse(findViewById<View>(R.id.btnMore).isVisible)
        }
        val request = FeedRequest(FeedRequest.Kind.COLLECTION, id.toString(), quotes[1].id)
        ActivityScenario.launch<FullViewActivity>(
            FullViewActivity.intent(context, request, title = "For the hard days")
        ).show {
            wait { pager()?.adapter?.itemCount == 3 }
            assertEquals("For the hard days", findViewById<TextView>(R.id.heading).text.toString())
            findViewById<View>(R.id.btnCollect).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val sheet = supportFragmentManager.fragments.first().childFragmentManager.fragments
                .filterIsInstance<DialogFragment>().single()
            wait { (sheet.dialog?.findViewById<RecyclerView>(R.id.list)?.adapter?.itemCount ?: 0) >= 1 }
            sheet.picture("collection_sheet")
        }
        runBlocking { repository.deleteCollection(id) }
        ActivityScenario.launch<CollectionActivity>(CollectionActivity.intent(context, id)).show { wait { isFinishing } }
    }

    @Test
    fun `writing your own words leads to the cards`() {
        val repository = QuoteRepository.get(context)
        var id = 0L
        ActivityScenario.launch<StudioActivity>(StudioActivity.intent(context)).show {
            val next = findViewById<View>(R.id.btnNext)
            assertFalse("nothing written yet", next.isEnabled)
            findViewById<TextView>(R.id.words).text = "  Small steps,\n\n every day. "
            findViewById<TextView>(R.id.author).text = "Me"
            assertTrue(next.isEnabled)
            picture("studio")
            next.performClick()
            wait { isFinishing }
            assertEquals(ShareActivity::class.java.name, startedActivity())
            id = runBlocking { repository.ownQuotes().single { it.text == "Small steps, every day." }.id }
        }
        assertEquals("Me", prefs.studioName)
        ActivityScenario.launch<CollectionActivity>(CollectionActivity.own(context)).show {
            wait { (findViewById<RecyclerView>(R.id.quotes).adapter?.itemCount ?: 0) >= 1 }
            assertEquals(getString(R.string.own_quotes), findViewById<TextView>(R.id.heading).text.toString())
            picture("own_quotes")
        }
        ActivityScenario.launch<ShareActivity>(ShareActivity.intent(context, id, "test")).show {
            wait { findViewById<android.widget.ImageView>(R.id.preview).drawable != null }
        }
        ActivityScenario.launch<StudioActivity>(StudioActivity.edit(context, id)).show {
            wait { findViewById<TextView>(R.id.words).text.isNotEmpty() }
            findViewById<TextView>(R.id.words).text = "Small steps, most days."
            findViewById<View>(R.id.btnNext).performClick()
            wait { isFinishing }
        }
        runBlocking {
            assertEquals("Small steps, most days.", repository.byId(id)?.text)
            repository.deleteOwn(id)
        }
        ActivityScenario.launch<StudioActivity>(StudioActivity.edit(context, id)).show { wait { isFinishing } }
        prefs.studioName = ""
    }

    @Test
    fun `the theme of the week opens fifty quotes`() {
        ActivityScenario.launch<FullViewActivity>(
            FullViewActivity.intent(context, FeedRequest(FeedRequest.Kind.WEEK))
        ).show {
            wait { pager()?.adapter?.itemCount == 50 }
            assertTrue(findViewById<TextView>(R.id.heading).text.startsWith("This week: "))
        }
    }

    @Test
    fun `the video tab keeps the story size`() {
        val id = QuoteIds.idOf("Great hopes make great men.")
        ActivityScenario.launch<ShareActivity>(ShareActivity.intent(context, id, "test")).show {
            val tabs = findViewById<com.google.android.material.tabs.TabLayout>(R.id.sizes)
            assertEquals(4, tabs.tabCount)
            tabs.getTabAt(2)?.select()
            assertFalse(findViewById<View>(R.id.videoMark).isVisible)
            tabs.getTabAt(3)?.select()
            assertTrue(findViewById<View>(R.id.videoMark).isVisible)
            val model = ViewModelProvider(this)[com.example.motivational.qoutes.share.ShareViewModel::class.java]
            assertTrue(model.asVideo)
            assertEquals(com.example.motivational.qoutes.share.CardSize.STORY, model.size)
            wait { findViewById<android.widget.ImageView>(R.id.preview).drawable != null }
            picture("share_video")
        }
    }

    @Test
    fun `sharing the week`() {
        val repository = QuoteRepository.get(context)
        runBlocking { repository.byTopic("hope").take(8).forEach { repository.markRead(it) } }
        ActivityScenario.launch<ShareActivity>(ShareActivity.weekIntent(context, "test")).show {
            val preview = findViewById<android.widget.ImageView>(R.id.preview)
            wait { preview.drawable != null }
            assertEquals(getString(R.string.share_week), findViewById<TextView>(R.id.heading).text.toString())
            repeat(40) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
            picture("share_week")
        }
    }

    @Test
    fun `reading opens at the tapped quote`() {
        val second = runBlocking { QuoteRepository.get(context).today()[1] }
        val intent = FullViewActivity.intent(context, FeedRequest(FeedRequest.Kind.TODAY, quoteId = second.id))
        ActivityScenario.launch<FullViewActivity>(intent).show {
            wait { pager()?.adapter?.itemCount == 6 }
            assertEquals(1, pager().currentItem)
            picture("reading")
        }
    }

    private fun open(link: String): List<android.content.Intent> {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))
            .addCategory(android.content.Intent.CATEGORY_BROWSABLE).setPackage(context.packageName)
        val target = context.packageManager.queryIntentActivities(intent, 0)
        if (target.isEmpty()) return emptyList()
        assertEquals(LinkActivity::class.java.name, target.single().activityInfo.name)
        val app = shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
        while (app.nextStartedActivity != null) Unit
        ActivityScenario.launch<LinkActivity>(intent.setClass(context, LinkActivity::class.java)).use { link ->
            // Without a quote to look up it is gone before launch returns.
            if (link.state != Lifecycle.State.DESTROYED) link.onActivity { activity -> wait { activity.isFinishing } }
        }
        // Robolectric hands out startActivities back to front; on a phone the last one is on top.
        return generateSequence { app.nextStartedActivity }.toList().reversed()
    }

    @Test
    fun `a shared link opens its quote, over the home screen`() {
        val id = QuoteIds.idOf("Great hopes make great men.")
        val started = open("https://dailyquotes-f83a0.web.app/q/${QuoteIds.encode(id)}?c=whatsapp")
        assertEquals(
            listOf(MainActivity::class.java.name, FullViewActivity::class.java.name), started.map { it.component?.className }
        )
        ActivityScenario.launch<FullViewActivity>(started.last()).show {
            wait { (pager().adapter?.itemCount ?: 0) >= 1 }
            assertEquals(0, pager().currentItem)
            val model = ViewModelProvider(supportFragmentManager.fragments.single())[FeedViewModel::class.java]
            assertEquals(id, model.quotes.value?.first()?.id)
        }
    }

    @Test
    fun `a link to a quote that is not here opens the home screen`() {
        for (link in listOf("zzzzzzzz", "not-a-code", "00000000/more")) {
            val started = open("https://dailyquotes-f83a0.web.app/q/$link")
            assertEquals(link, listOf(MainActivity::class.java.name), started.map { it.component?.className })
        }
        assertTrue("the site's other pages stay in the browser", open("https://dailyquotes-f83a0.web.app/privacy").isEmpty())
        assertTrue(open("https://example.org/q/zzzzzzzz").isEmpty())
        assertTrue(open("http://dailyquotes-f83a0.web.app/q/zzzzzzzz").isEmpty())
    }

    @Test
    fun `a notification opens its own quote first`() {
        val id = QuoteIds.idOf("Great hopes make great men.")
        val intent = FullViewActivity.intent(
            context, FeedRequest(FeedRequest.Kind.SINGLE, quoteId = id), FullViewActivity.SOURCE_NOTIFICATION
        )
        ActivityScenario.launch<FullViewActivity>(intent).show {
            wait { (pager()?.adapter?.itemCount ?: 0) > 50 }
            assertEquals(0, pager().currentItem)
            picture("from_notification")
            findViewById<View>(R.id.btnFav).performClick()
            wait { runBlocking { id in QuoteRepository.get(context).favouriteIds() } }
        }
    }

    @Test
    fun `favourites can be empty`() {
        ActivityScenario.launch<FullViewActivity>(
            FullViewActivity.intent(context, FeedRequest(FeedRequest.Kind.FAVOURITES))
        ).show {
            runBlocking {
                val repository = QuoteRepository.get(context)
                repository.favourites().forEach { repository.setFavourite(it, false) }
            }
            wait {
                findViewById<View>(R.id.empty)?.isVisible == true || findViewById<View>(R.id.actions)?.isVisible == true
            }
            picture("favourites")
        }
    }

    @Test
    fun search() {
        ActivityScenario.launch(SearchActivity::class.java).show {
            findViewById<android.widget.EditText>(R.id.input).setText("Dream")
            val results = findViewById<RecyclerView>(R.id.results)
            wait {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
                (results.adapter?.itemCount ?: 0) > 50
            }
            picture("search")
        }
    }

    @Test
    fun reminders() {
        prefs.remindersOn = true
        prefs.reminderTimes = listOf(8 * 60, 21 * 60)
        ActivityScenario.launch(SettingsActivity::class.java).show { picture("reminders") }
    }

    @Test
    fun `sharing a quote that no longer exists closes the screen`() {
        ActivityScenario.launch<ShareActivity>(ShareActivity.intent(context, 1L, "test")).show {
            wait { isFinishing }
        }
    }

    @Test
    fun share() {
        val id = QuoteIds.idOf("Great hopes make great men.")
        ActivityScenario.launch<ShareActivity>(ShareActivity.intent(context, id, "test")).show {
            val preview = findViewById<android.widget.ImageView>(R.id.preview)
            wait { preview.drawable != null }
            picture("share")
            val designs = findViewById<RecyclerView>(R.id.designs)
            wait { (designs.findViewHolderForAdapterPosition(1)?.itemView
                ?.findViewById<android.widget.ImageView>(R.id.image)?.drawable) != null }
            repeat(40) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
            picture("share")
        }
    }
}
