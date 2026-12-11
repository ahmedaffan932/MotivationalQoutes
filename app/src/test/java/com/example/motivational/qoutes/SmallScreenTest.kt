package com.example.motivational.qoutes

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.DialogFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.viewpager2.widget.ViewPager2
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.motivational.qoutes.activities.MainActivity
import com.example.motivational.qoutes.start.StartActivity
import com.example.motivational.qoutes.utils.Prefs
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** The smallest phone, landscape, and large text: everything must stay reachable. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SmallScreenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = Prefs.get(context)
    private val folder = File("build/screens").apply { mkdirs() }

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        prefs.guideSeen = true
        prefs.referrerHandled = true
        prefs.remindersOn = false
        prefs.reminderPromptShown = true
        prefs.firstOpenDone = true
        prefs.startPending = false
        prefs.topics = emptyList()
        prefs.cardsShared = 0
        prefs.recapOffered = LocalDate.now().toEpochDay()
        shadowOf(AppWidgetManager.getInstance(context)).setRequestPinAppWidgetSupported(true)
    }

    private fun wait(until: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!until() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue("the screen did not finish loading", until())
    }

    private fun View.save(name: String) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun AppCompatActivity.lay(): View = window.decorView.also {
        val metrics = resources.displayMetrics
        it.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY)
        )
        it.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Inside the window, or inside something that scrolls. */
    private fun View.assertReachable(root: View) {
        var parent = parent
        while (parent is View) {
            if (parent is ScrollView || parent is NestedScrollView) return
            parent = (parent as View).parent
        }
        val box = Rect(0, 0, width, height)
        (root as ViewGroup).offsetDescendantRectToMyCoords(this, box)
        val name = if (id == View.NO_ID) javaClass.simpleName else resources.getResourceEntryName(id)
        assertTrue("$name has no size", width > 0 && height > 0)
        assertTrue(
            "$name $box is outside ${root.width} x ${root.height}",
            box.left >= 0 && box.top >= 0 && box.right <= root.width && box.bottom <= root.height
        )
    }

    private fun checkHome(name: String) {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            wait { (activity.findViewById<ViewPager2>(R.id.pager)?.adapter?.itemCount ?: 0) > 30 }
            wait { activity.findViewById<View>(R.id.streakChip).isVisible }
            val root = activity.lay()
            root.save("home_$name")
            val actions = activity.findViewById<ViewGroup>(R.id.actions)
            (actions.children + activity.findViewById<View>(R.id.streakChip) + activity.findViewById<View>(R.id.btnLead))
                .forEach { it.assertReachable(root) }
            val words = activity.findViewById<TextView>(R.id.quote)
            assertTrue("the quote is cut off", words.layout.height <= words.height)
            activity.findViewById<View>(R.id.streakChip).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val sheet = activity.supportFragmentManager.findFragmentByTag("streak") as DialogFragment
            wait { (sheet.dialog?.findViewById<ViewGroup>(R.id.days)?.childCount ?: 0) == 7 }
            assertTrue("the streak sheet scrolls", sheet.requireView() is NestedScrollView)
        }
        scenario.close()
    }

    private fun checkStart(name: String) {
        val scenario = ActivityScenario.launch<StartActivity>(StartActivity.firstSteps(context))
        scenario.onActivity { activity ->
            for (step in listOf("topics", "time", "widget")) {
                val root = activity.lay()
                root.save("start_${step}_$name")
                for (id in listOf(R.id.btnNext, R.id.btnSkip)) activity.findViewById<View>(id).assertReachable(root)
                val content = activity.findViewById<View>(
                    when (step) {
                        "topics" -> R.id.topics
                        "time" -> R.id.times
                        else -> R.id.sampleWidget
                    }
                )
                content.assertReachable(root)
                activity.findViewById<View>(R.id.btnSkip).performClick()
            }
        }
        scenario.close()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `the smallest phone`() {
        checkHome("320")
        checkStart("320")
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `large text`() {
        RuntimeEnvironment.setFontScale(1.5f)
        checkHome("large")
        checkStart("large")
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun landscape() {
        checkHome("land")
        checkStart("land")
    }
}
