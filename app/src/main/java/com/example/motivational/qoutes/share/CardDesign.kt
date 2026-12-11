package com.example.motivational.qoutes.share

import android.graphics.Typeface
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import com.example.motivational.qoutes.R

/** Pixel size of a card, and the strips other apps cover with their own buttons. */
data class CardSize(
    val name: String,
    val width: Int,
    val height: Int,
    val safeTop: Int = 0,
    val safeBottom: Int = 0,
) {
    companion object {
        /** 9:16 for WhatsApp Status, Instagram and Facebook Stories, Snapchat and TikTok. */
        val STORY = CardSize("story", 1080, 1920, safeTop = 250, safeBottom = 300)
        val POST = CardSize("post", 1080, 1350)
        val SQUARE = CardSize("square", 1080, 1080)
        val PIN = CardSize("pin", 1000, 1500)
        val THUMBNAIL = CardSize("thumbnail", 270, 480)

        /** Leaves room for the clock at the top and the dock at the bottom. */
        fun wallpaper(width: Int, height: Int) =
            CardSize("wallpaper", width, height, safeTop = height * 28 / 100, safeBottom = height * 18 / 100)
    }
}

/** Fonts every Android phone has, plus the one in the app. */
enum class Face(val family: String?, val style: Int) {
    SANS("sans-serif-medium", Typeface.NORMAL),
    LIGHT("sans-serif-light", Typeface.NORMAL),
    BLACK("sans-serif-black", Typeface.NORMAL),
    CONDENSED("sans-serif-condensed", Typeface.BOLD),
    SERIF("serif", Typeface.NORMAL),
    SERIF_BOLD("serif", Typeface.BOLD),
    SERIF_ITALIC("serif", Typeface.ITALIC),
    SCRIPT("cursive", Typeface.BOLD),
    TYPEWRITER("serif-monospace", Typeface.BOLD),
    HAND("casual", Typeface.BOLD),
    RALEWAY(null, Typeface.BOLD),
}

enum class Decor {
    NONE, RULE, SIDE_BAR, BORDER, DOUBLE_BORDER, CORNERS, BIG_QUOTE, CIRCLES, SUNBURST,
    GRAIN, RULED, GRID, FRAME, STARS, MOON, AURORA, HILLS, BLOCK,
}

sealed interface Background {
    data class Solid(@ColorInt val color: Int) : Background

    /** Top-left to bottom-right, or straight down when [vertical]. */
    data class Gradient(val colors: List<Int>, val vertical: Boolean = false) : Background

    /** A bundled photo, or the user's own when [image] is null. Always darkened under the text. */
    data class Photo(@DrawableRes val image: Int?) : Background
}

data class CardDesign(
    val id: String,
    val background: Background,
    /** The quote. */
    @ColorInt val ink: Int,
    /** The author, the app mark and decoration. */
    @ColorInt val accent: Int,
    val face: Face,
    val decor: Set<Decor> = emptySet(),
    val centered: Boolean = true,
    val capitals: Boolean = false,
    /** Typographic quote marks around the words. Off where a big mark is drawn instead. */
    val quoteMarks: Boolean = Decor.BIG_QUOTE !in decor && !capitals,
) {
    val usesOwnPhoto get() = background == Background.Photo(null)
}

object CardDesigns {
    /** The user's own photo. Offered first, but never the default. */
    val ownPhoto = CardDesign(
        "own_photo", Background.Photo(null), WHITE, WHITE, Face.RALEWAY, setOf(Decor.RULE)
    )

    val all: List<CardDesign> = listOf(
        // Gradient
        CardDesign("sunset", gradient(0xC2410C, 0xBE185D, 0x581C87), WHITE, rgb(0xFFE3C2), Face.SANS, setOf(Decor.BIG_QUOTE)),
        CardDesign("ocean", gradient(0x0B3954, 0x0F5E7A, 0x087E8B), WHITE, rgb(0xCBEFF5), Face.RALEWAY, setOf(Decor.CIRCLES, Decor.RULE)),
        CardDesign("violet", gradient(0x3B1A78, 0x6D28D9, 0xA21CAF), WHITE, rgb(0xF3D9FF), Face.SERIF_ITALIC, setOf(Decor.RULE)),
        CardDesign("forest", gradient(0x064E3B, 0x0B6157, 0x155E75), WHITE, rgb(0xC9F2DF), Face.SERIF, setOf(Decor.BORDER)),
        CardDesign("peach", gradient(0xFFE8D6, 0xFFD3C2, 0xF8C9D8), rgb(0x4A1D2B), rgb(0x9B2C4D), Face.SERIF_BOLD, setOf(Decor.CIRCLES, Decor.RULE)),
        // Clean type
        CardDesign("ivory", solid(0xFAF5EA), rgb(0x2B2622), rgb(0x9A4520), Face.SERIF, setOf(Decor.RULE)),
        CardDesign("plain", solid(0xFFFFFF), rgb(0x141414), rgb(0x444444), Face.RALEWAY, setOf(Decor.SIDE_BAR), centered = false),
        CardDesign("sage", solid(0xDCE5D6), rgb(0x22352A), rgb(0x3C6346), Face.SERIF_ITALIC, setOf(Decor.BIG_QUOTE)),
        CardDesign("blush", solid(0xF9E1DD), rgb(0x4A1F2A), rgb(0xA0304F), Face.SCRIPT, setOf(Decor.RULE)),
        CardDesign("sky", solid(0xDDEBF7), rgb(0x15324D), rgb(0x245A94), Face.LIGHT, setOf(Decor.BORDER)),
        // Bold poster
        CardDesign("sunny", solid(0xFFD400), rgb(0x111111), rgb(0x3A2F00), Face.CONDENSED, setOf(Decor.BLOCK), centered = false, capitals = true),
        CardDesign("signal", solid(0xC81E3A), WHITE, rgb(0xFFE4E6), Face.BLACK, setOf(Decor.BIG_QUOTE), capitals = true),
        CardDesign("stage", solid(0x0B0B0B), WHITE, rgb(0xFFD400), Face.CONDENSED, setOf(Decor.SIDE_BAR), centered = false, capitals = true),
        CardDesign("cobalt", solid(0x1D3FBB), WHITE, rgb(0xFFE14D), Face.BLACK, setOf(Decor.SUNBURST)),
        CardDesign("mint", solid(0xB8F2D8), rgb(0x0B3B2E), rgb(0x14624C), Face.BLACK, setOf(Decor.CIRCLES), centered = false),
        // Night
        CardDesign("stars", down(0x0B1026, 0x1B2A4A), rgb(0xF5F3E7), rgb(0xF0C75E), Face.SERIF, setOf(Decor.STARS, Decor.RULE)),
        CardDesign("moon", down(0x10152B, 0x2A1E4A), rgb(0xF4F1FF), rgb(0xC9C2F0), Face.RALEWAY, setOf(Decor.STARS, Decor.MOON)),
        CardDesign("aurora", down(0x04121C, 0x082A2E), WHITE, rgb(0xA7F3D0), Face.LIGHT, setOf(Decor.AURORA, Decor.STARS)),
        CardDesign("dusk", down(0x1A1A3D, 0x4A2457, 0x8A3B3F), rgb(0xFFF3E6), rgb(0xFFD9B8), Face.SERIF_ITALIC, setOf(Decor.HILLS, Decor.RULE)),
        CardDesign("gold", solid(0x16161A), rgb(0xEFE0B5), rgb(0xCDA83A), Face.SERIF, setOf(Decor.DOUBLE_BORDER, Decor.RULE)),
        // Paper
        CardDesign("parchment", solid(0xF3E7CF), rgb(0x3B2A1A), rgb(0x7A4A1E), Face.SERIF, setOf(Decor.GRAIN, Decor.DOUBLE_BORDER)),
        CardDesign("notebook", solid(0xFFFDF5), rgb(0x1F3A6E), rgb(0x9B2C2C), Face.HAND, setOf(Decor.RULED), centered = false),
        CardDesign("kraft", solid(0xD3B489), rgb(0x2A1B0D), rgb(0x4B2F14), Face.TYPEWRITER, setOf(Decor.GRAIN, Decor.CORNERS)),
        CardDesign("framed", solid(0xE0D2BE), rgb(0x2F2A26), rgb(0x6B4E32), Face.SERIF_ITALIC, setOf(Decor.FRAME, Decor.RULE)),
        CardDesign("graph", solid(0xF6FAF7), rgb(0x1E3A34), rgb(0x2F6B5B), Face.TYPEWRITER, setOf(Decor.GRID, Decor.RULE)),
        // Photo
        CardDesign("lion", photo(R.drawable.rp38), WHITE, rgb(0xFFE3A8), Face.RALEWAY, setOf(Decor.RULE)),
        CardDesign("shadow", photo(R.drawable.rp39), WHITE, rgb(0xF3DFC1), Face.SERIF_ITALIC, setOf(Decor.BIG_QUOTE)),
        CardDesign("galaxy", photo(R.drawable.rp22), WHITE, rgb(0xD6DCFF), Face.LIGHT, setOf(Decor.BORDER)),
        CardDesign("wave", photo(R.drawable.rp26), WHITE, rgb(0xD4F5F5), Face.SERIF, setOf(Decor.RULE)),
        CardDesign("summit", photo(R.drawable.rp1), WHITE, WHITE, Face.CONDENSED, setOf(Decor.SIDE_BAR), centered = false, capitals = true),
    )

    val default: CardDesign get() = all.first()

    fun find(id: String?): CardDesign? = (all + ownPhoto).firstOrNull { it.id == id }
}

private const val WHITE = -0x1

private fun rgb(value: Int): Int = value or 0xFF000000.toInt()
private fun solid(color: Int) = Background.Solid(rgb(color))
private fun gradient(vararg colors: Int) = Background.Gradient(colors.map(::rgb))
private fun down(vararg colors: Int) = Background.Gradient(colors.map(::rgb), vertical = true)
private fun photo(@DrawableRes image: Int) = Background.Photo(image)
