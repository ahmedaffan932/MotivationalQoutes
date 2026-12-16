package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/** The room a screen keeps clear of the system bars, a cutout and (where asked) the keyboard. */
class SystemBarsTest {

    private val base = Edges(left = 4, top = 8, right = 4, bottom = 2)
    private val portrait = Edges(left = 0, top = 66, right = 0, bottom = 48)

    @Test
    fun keepsTheViewsOwnPaddingAndAddsTheBars() {
        assertEquals(Edges(4, 74, 4, 50), SystemBars.padding(base, portrait, imeBottom = 0, keyboard = false))
    }

    @Test
    fun landscapeSideBarAndCutoutArePaddedToo() {
        val landscape = Edges(left = 90, top = 0, right = 126, bottom = 0)
        assertEquals(Edges(94, 8, 130, 2), SystemBars.padding(base, landscape, imeBottom = 0, keyboard = false))
    }

    @Test
    fun anOpenKeyboardRaisesTheBottomOnlyWhereAsked() {
        assertEquals(Edges(4, 74, 4, 902), SystemBars.padding(base, portrait, imeBottom = 900, keyboard = true))
        assertEquals(Edges(4, 74, 4, 50), SystemBars.padding(base, portrait, imeBottom = 900, keyboard = false))
    }

    @Test
    fun aClosedKeyboardLeavesTheNavigationBarRoom() {
        assertEquals(Edges(4, 74, 4, 50), SystemBars.padding(base, portrait, imeBottom = 0, keyboard = true))
    }
}
