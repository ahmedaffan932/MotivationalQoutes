package com.example.motivational.qoutes

import com.example.motivational.qoutes.data.QuoteIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuoteIdsTest {

    /** Made with id_of() and code_of() in tools/quotes/build_quotes.py. Both sides must agree forever. */
    @Test
    fun `matches the ids the library is built with`() {
        assertEquals("0pvt8gnf", QuoteIds.encode(QuoteIds.idOf("Great hopes make great men.")))
        assertEquals(24555831983L, QuoteIds.idOf("Great hopes make great men."))
        assertEquals("cz8s694y", QuoteIds.encode(QuoteIds.idOf("Don't cry because it's over, smile because it happened.")))
        assertEquals(445897712798L, QuoteIds.idOf("Don't cry because it's over, smile because it happened."))
        assertEquals("4953rb5w", QuoteIds.encode(QuoteIds.idOf("I am 1 of 2 — café naïve İstanbul")))
        assertEquals(147274345660L, QuoteIds.idOf("I am 1 of 2 — café naïve İstanbul"))
        assertEquals("vv1phy06", QuoteIds.encode(QuoteIds.idOf("أجمل حب هو الذي نعثر عليه")))
        assertEquals(956761176070L, QuoteIds.idOf("أجمل حب هو الذي نعثر عليه"))
        assertEquals("s98ww7xh", QuoteIds.encode(QuoteIds.idOf("Hi!")))
        assertEquals(868955856817L, QuoteIds.idOf("Hi!"))
    }

    @Test
    fun `punctuation, case and spacing do not change an id`() {
        assertEquals(
            QuoteIds.idOf("Great hopes make great men."),
            QuoteIds.idOf("  “Great hopes, make GREAT men”  "),
        )
    }

    @Test
    fun `letters outside ASCII never collide into one empty key`() {
        assert(QuoteIds.idOf("أجمل حب هو الذي") != QuoteIds.idOf("الحياة قصيرة"))
    }

    @Test
    fun `codes survive the round trip and reject anything else`() {
        for (id in listOf(0L, 1L, 31L, 32L, 0xFFFFFFFFFFL, 123456789012L)) {
            assertEquals(id, QuoteIds.decode(QuoteIds.encode(id)))
        }
        assertEquals(5L, QuoteIds.decode("00000005"))
        assertNull(QuoteIds.decode("short"))
        assertNull(QuoteIds.decode("aaaaaaau"))
        assertNull(QuoteIds.decode("../../etc"))
    }
}
