package com.example.motivational.qoutes

import android.app.Application
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.motivational.qoutes.share.Background
import com.example.motivational.qoutes.share.CardDesign
import com.example.motivational.qoutes.share.CardDesigns
import com.example.motivational.qoutes.share.CardMotion
import com.example.motivational.qoutes.share.CardRecap
import com.example.motivational.qoutes.share.CardRenderer
import com.example.motivational.qoutes.share.CardSize
import com.example.motivational.qoutes.share.CardText
import com.example.motivational.qoutes.share.CardVideo
import com.example.motivational.qoutes.share.ShareIntents
import com.example.motivational.qoutes.share.ShareTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val renderer = CardRenderer(context)
    private val sizes = listOf(
        CardSize.STORY, CardSize.POST, CardSize.SQUARE, CardSize.PIN, CardSize.wallpaper(1440, 3088)
    )

    private fun text(quote: String, author: String = "Ralph Waldo Emerson") =
        CardText(quote, author, context.getString(R.string.app_name))

    private val short = text("Always do what you are afraid to do.")
    private val medium = text("If one advances confidently in the direction of his dreams, and endeavors to live the life which he has imagined, he will meet with a success unexpected in common hours.", "Henry David Thoreau")
    private val longest = text("It had long since come to my attention that people of accomplishment rarely sat back and let things happen to them. ".repeat(4).take(413).trim(), "Philip Stanhope, 4th Earl of Chesterfield")
    private val oneWord = text("Incomprehensibilities notwithstanding, counterrevolutionaries.", "")

    @Test
    fun `thirty designs with distinct names`() {
        assertEquals(30, CardDesigns.all.size)
        assertEquals(31, (CardDesigns.all + CardDesigns.ownPhoto).map { it.id }.toSet().size)
        assertEquals(CardDesigns.all[3], CardDesigns.find(CardDesigns.all[3].id))
    }

    @Test
    fun `every card in every size holds the longest quote`() {
        for (design in CardDesigns.all) for (size in sizes) for (words in listOf(short, medium, longest, oneWord)) {
            val fit = renderer.measure(words, design, size)
            assertTrue(
                "${design.id} ${size.name} ${words.quote.length} chars: ${fit.height} > ${fit.available}",
                fit.height <= fit.available
            )
            if (words == short) assertTrue("${design.id} ${size.name} too small", fit.textSize >= 60 * size.width / 1080f)
        }
    }

    private val recap = CardRecap(
        "My week in quotes", "23 – 29 Nov",
        listOf("7" to "Days", "1284" to "Read", "103" to "Saved", "365" to "Streak").map { CardRecap.Stat(it.first, it.second) }
    )

    @Test
    fun `the weekly numbers leave room for the quote on every card`() {
        val longest = text("Never let the odds keep you from doing what you know in your heart you were meant to do. ".repeat(2).take(180).trim(), "Philip Stanhope, 4th Earl of Chesterfield").copy(recap = recap)
        for (design in CardDesigns.all + CardDesigns.ownPhoto) for (size in sizes) for (words in listOf(short.copy(recap = recap), longest)) {
            val fit = renderer.measure(words, design, size)
            assertTrue("${design.id} ${size.name}: ${fit.height} > ${fit.available}", fit.height <= fit.available)
        }
    }

    @Test
    fun `the layers of a film laid over each other are the card`() {
        val size = CardSize("test", 270, 480, safeTop = 60, safeBottom = 70)
        val photo = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(90, 120, 60)) }
        for (design in CardDesigns.all + CardDesigns.ownPhoto) for (words in listOf(medium, oneWord, short.copy(recap = recap))) {
            val card = renderer.render(words, design, size, photo)
            val layers = renderer.layers(words, design, size, photo)
            assertEquals(CardRenderer.Layer.entries.size, layers.size)
            val stacked = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
            Canvas(stacked).apply { layers.forEach { drawBitmap(it, 0f, 0f, null) } }
            var different = 0
            for (x in 0 until size.width step 3) for (y in 0 until size.height step 3) {
                val a = card.getPixel(x, y)
                val b = stacked.getPixel(x, y)
                val gap = maxOf(
                    Math.abs(Color.red(a) - Color.red(b)), Math.abs(Color.green(a) - Color.green(b)),
                    Math.abs(Color.blue(a) - Color.blue(b))
                )
                if (gap > 8) different++
            }
            assertTrue("${design.id}: $different pixels differ", different <= 12)
        }
    }

    @Test
    fun `the words move in and then stand still`() {
        fun pose(layer: CardRenderer.Layer, seconds: Float) = CardMotion.pose(layer, seconds)
        val quote = CardRenderer.Layer.QUOTE
        val author = CardRenderer.Layer.AUTHOR
        val end = CardMotion.Pose(1f, 1f, 0f)
        assertEquals(CardMotion.Pose(0.5f, 0.94f, 0.03f), pose(quote, 0f))
        assertTrue("readable as the still of the film", pose(author, 0f).alpha > 0.3f)
        assertEquals(end, pose(quote, 1.6f))
        assertTrue("the name follows the words", pose(author, 1.2f).alpha < pose(quote, 1.2f).alpha)
        assertEquals(end, pose(author, CardMotion.SECONDS.toFloat()))
        var last = 1f
        for (frame in 0 until CardMotion.FRAMES) {
            val scale = pose(CardRenderer.Layer.BACKDROP, frame.toFloat() / CardMotion.FPS).scale
            assertTrue("never shows an edge, never jumps", scale in last..1.06f && scale - last < 0.001f)
            last = scale
        }
    }

    @Test
    fun `a film travels as a video`() {
        val film = Uri.parse("content://com.example.provider/share/a.mp4")
        val intent = ShareIntents.to(context, ShareTargets.all.first(), film, "caption", CardVideo.MIME)
        assertEquals("video/mp4", intent.type)
        assertEquals(film, intent.clipData?.getItemAt(0)?.uri)
    }

    @Test
    fun `cards come out at the exact size`() {
        for (size in sizes) {
            val card = renderer.render(short, CardDesigns.default, size)
            assertEquals(size.width, card.width)
            assertEquals(size.height, card.height)
        }
    }

    @Test
    fun `text is readable on every background`() {
        for (design in CardDesigns.all) {
            val behind = when (val background = design.background) {
                is Background.Solid -> listOf(if (design.id == "framed") 0xFFFFFCF6.toInt() else background.color)
                is Background.Gradient -> background.colors
                // White under the 45% darkening every photo gets is the worst case; text also has a shadow.
                is Background.Photo -> listOf(ColorUtils.compositeColors(0x73000000, 0xFFBBBBBB.toInt()))
            }
            for (color in behind) {
                val ink = ColorUtils.calculateContrast(design.ink, color)
                val accent = ColorUtils.calculateContrast(design.accent, color)
                val needed = if (design.background is Background.Photo) 3.0 else 4.5
                assertTrue("${design.id} quote ${"%.1f".format(ink)} on ${Integer.toHexString(color)}", ink >= needed)
                assertTrue("${design.id} author ${"%.1f".format(accent)} on ${Integer.toHexString(color)}", accent >= 3.0)
            }
        }
    }

    @Test
    fun `the user's own photo fills the card`() {
        val photo = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val card = renderer.render(short, CardDesigns.ownPhoto, CardSize.STORY, photo)
        for ((x, y) in listOf(4 to 4, 1075 to 4, 4 to 900)) {
            val pixel = card.getPixel(x, y)
            assertTrue(Color.red(pixel) > 100 && Color.green(pixel) < 20)
        }
    }

    @Test
    fun `share intents carry a JPEG, a caption and read permission`() {
        val card = Uri.parse("content://com.example.provider/share/a.jpg")
        for (target in ShareTargets.all) {
            val intent = ShareIntents.to(context, target, card, "caption")
            assertEquals(target.packageName, intent.`package`)
            assertEquals("image/jpeg", intent.type)
            assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertEquals(card, intent.clipData?.getItemAt(0)?.uri)
            if (intent.action == Intent.ACTION_SEND) {
                assertEquals(card, IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
                assertEquals("caption", intent.getStringExtra(Intent.EXTRA_TEXT))
            } else {
                assertEquals(card, intent.data)
            }
        }
        assertTrue(ClipDescription.compareMimeTypes(ShareIntents.MIME, "image/*"))
    }

    /** Writes contact sheets to app/build/cards for a person to look at. */
    @Test
    fun `draw contact sheets`() {
        val folder = File("build/cards").apply { mkdirs() }
        sheet(CardDesigns.all.map { it to medium }, CardSize.STORY, 10, 0.2f).save(File(folder, "story_medium.png"))
        sheet(CardDesigns.all.map { it to short }, CardSize.SQUARE, 10, 0.2f).save(File(folder, "square_short.png"))
        sheet(CardDesigns.all.map { it to longest }, CardSize.POST, 10, 0.2f).save(File(folder, "post_longest.png"))
        val week = medium.copy(recap = recap)
        sheet(CardDesigns.all.map { it to week }, CardSize.STORY, 10, 0.2f).save(File(folder, "week_story.png"))
        sheet(CardDesigns.all.map { it to week }, CardSize.SQUARE, 10, 0.2f).save(File(folder, "week_square.png"))
        sheet(
            listOf("sunset", "stage", "gold", "notebook").map { CardDesigns.find(it)!! to short },
            CardSize.STORY, 4, 0.4f
        ).save(File(folder, "closeup.png"))
    }

    private fun sheet(cards: List<Pair<CardDesign, CardText>>, size: CardSize, columns: Int, scale: Float): Bitmap {
        val w = (size.width * scale).toInt()
        val h = (size.height * scale).toInt()
        val gap = 8
        val rows = (cards.size + columns - 1) / columns
        val sheet = Bitmap.createBitmap(columns * (w + gap) + gap, rows * (h + gap) + gap, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(Color.GRAY) }
        cards.forEachIndexed { i, (design, words) ->
            val card = renderer.render(words, design, size)
            val small = Bitmap.createScaledBitmap(card, w, h, true)
            canvas.drawBitmap(small, (gap + (i % columns) * (w + gap)).toFloat(), (gap + (i / columns) * (h + gap)).toFloat(), null)
            card.recycle()
        }
        return sheet
    }

    private fun Bitmap.save(file: File) =
        file.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
}
