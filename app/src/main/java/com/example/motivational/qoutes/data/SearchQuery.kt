package com.example.motivational.qoutes.data

/** Turns what a person typed into an FTS4 expression that can never be a syntax error. */
object SearchQuery {
    private const val MAX_WORDS = 8

    /** "Love's labour" -> `love* s* labour*`, or null when there is nothing to search for. */
    fun toMatch(input: String): String? = words(input)
        .take(MAX_WORDS)
        .joinToString(" ") { "$it*" }
        .ifEmpty { null }

    fun topic(slug: String): String = "topics:${words(slug).joinToString("")}"

    // The index splits on everything that is not a letter or digit, so the query does too.
    // Lower case also stops AND, OR, NOT and NEAR from being read as operators.
    private fun words(input: String): List<String> = input.lowercase()
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.isNotEmpty() }
}
