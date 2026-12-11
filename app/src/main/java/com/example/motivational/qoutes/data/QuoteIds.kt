package com.example.motivational.qoutes.data

import java.security.MessageDigest

/**
 * Stable quote ids. tools/quotes/build_quotes.py implements exactly the same two steps; the test
 * vectors in QuoteIdsTest keep both sides honest.
 */
object QuoteIds {
    /** Shorter keys say too little about the text, so the raw text is hashed instead. */
    private const val MIN_KEY = 8
    private const val ID_BYTES = 5
    private const val ALPHABET = "0123456789abcdefghjkmnpqrstvwxyz"
    private const val CODE_LENGTH = 8

    /** Letters and digits only (ASCII, lower case), so punctuation fixes do not change an id. */
    fun keyOf(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                in 'a'..'z', in '0'..'9' -> append(c)
                in 'A'..'Z' -> append(c + ('a' - 'A'))
            }
        }
    }

    fun idOf(text: String): Long {
        val key = keyOf(text)
        val source = if (key.length >= MIN_KEY) key else text.trim()
        val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray(Charsets.UTF_8))
        var id = 0L
        for (i in 0 until ID_BYTES) id = (id shl 8) or (digest[i].toLong() and 0xff)
        return id
    }

    /** Eight characters for links, for example `7zk0q4xm`. */
    fun encode(id: Long): String {
        val out = CharArray(CODE_LENGTH)
        var rest = id
        for (i in CODE_LENGTH - 1 downTo 0) {
            out[i] = ALPHABET[(rest and 31).toInt()]
            rest = rest ushr 5
        }
        return String(out)
    }

    /** For analytics: which quote, or only that it was someone's own. */
    fun label(id: Long): String = if (id < 0) "own" else encode(id)

    fun decode(code: String): Long? {
        if (code.length != CODE_LENGTH) return null
        var id = 0L
        for (c in code.lowercase()) {
            val value = ALPHABET.indexOf(c)
            if (value < 0) return null
            id = (id shl 5) or value.toLong()
        }
        return id
    }
}
