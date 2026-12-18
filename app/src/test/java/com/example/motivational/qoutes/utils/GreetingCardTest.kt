package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GreetingCardTest {
    @Test
    fun cleanNameNormalizesWhitespace() {
        for (raw in listOf(null, "", "   ")) assertNull(GreetingCard.cleanName(raw))
        assertEquals("Ali", GreetingCard.cleanName(" Ali "))
        assertEquals("Ali Khan", GreetingCard.cleanName("Ali\n\nKhan"))
        assertEquals("Ali Khan", GreetingCard.cleanName("Ali\t\u00a0Khan"))
    }

    @Test
    fun cleanNameTrimsAfterCuttingAndKeepsSurrogatePairsWhole() {
        assertEquals("a".repeat(24), GreetingCard.cleanName("a".repeat(30)))
        val prefix = "a".repeat(23)
        assertEquals(prefix, GreetingCard.cleanName(prefix + "😀"))
        assertEquals(prefix, GreetingCard.cleanName(prefix + " Khan"))
        val fits = "a".repeat(22) + "😀"
        assertEquals(fits, GreetingCard.cleanName(fits + "!"))
    }

    @Test
    fun linesUseOnlyTheNamesPresentAndPreserveTheWish() {
        val body = "Happy New Year!\n\n— Author"
        fun lines(to: String?, from: String?) =
            GreetingCard.lines(to, body, from, { "Dear $it," }, { "— $it" })

        assertEquals(CardLines("Dear Ammi,", body, "— Sara"), lines(" Ammi", "Sara "))
        assertEquals(CardLines("Dear Ammi,", body, null), lines("Ammi", null))
        assertEquals(CardLines(null, body, "— Sara"), lines(null, "Sara"))
        assertEquals(CardLines(null, body, null), lines(null, null))
        assertEquals(CardLines(null, body, null), lines("   ", " "))
    }
}
