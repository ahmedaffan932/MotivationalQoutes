package com.example.motivational.qoutes.ads

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

/**
 * The native's MediaView gets the reserved slot (native_ad_slot_height) less 12sdp: 4sdp of
 * padding above and below and 4sdp under the button (admob_small_native_ad_lctr.xml). It must
 * stay at least 120dp tall on every screen width and density.
 */
class NativeAdSlotTest {

    private fun slotValue(folder: String): String {
        val file = File("src/main/res/$folder/dimens.xml")
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            .getElementsByTagName("dimen")
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node.attributes.getNamedItem("name")?.nodeValue == "native_ad_slot_height") {
                return node.textContent.trim()
            }
        }
        throw AssertionError("native_ad_slot_height is missing in $folder")
    }

    /** [value] in dp, where 1sdp is [sdp] dp. */
    private fun toDp(value: String, sdp: Double): Double = when {
        value.startsWith("@dimen/_") && value.endsWith("sdp") ->
            value.removePrefix("@dimen/_").removeSuffix("sdp").toDouble() * sdp
        value.endsWith("dp") -> value.removeSuffix("dp").toDouble()
        else -> throw AssertionError("unexpected native_ad_slot_height $value")
    }

    private fun assertMediaViewAtLeast120dp(folder: String, sdp: Double) {
        val slotDp = toDp(slotValue(folder), sdp)
        for (density in listOf(1.0, 1.5, 2.0, 2.625, 2.75, 3.0, 3.5, 4.0)) {
            // Rounded to whole pixels, as getDimensionPixelSize does.
            fun px(dp: Double) = (dp * density).roundToInt()
            val mediaDp = (px(slotDp) - 3 * px(4 * sdp)) / density
            assertTrue("$folder at density $density: MediaView ${mediaDp}dp", mediaDp >= 120.0)
        }
    }

    /** Under 330dp wide the sdp library uses 1sdp = 1dp. */
    @Test
    fun narrowPhones() = assertMediaViewAtLeast120dp("values", sdp = 1.0)

    /** From 330dp wide 1sdp is 1.1dp, and more on wider screens. */
    @Test
    fun from330dpWide() = assertMediaViewAtLeast120dp("values-sw330dp", sdp = 1.1)
}
