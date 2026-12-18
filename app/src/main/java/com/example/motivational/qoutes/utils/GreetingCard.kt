package com.example.motivational.qoutes.utils

data class CardLines(val greeting: String?, val body: String, val signature: String?)

object GreetingCard {
    const val NAME_MAX = 24
    private val whitespace = Regex("[\\s\\p{Z}\\u0085\\u001C-\\u001F]+")

    fun cleanName(raw: String?): String? {
        val name = raw?.replace(whitespace, " ")?.trim() ?: return null
        var end = minOf(name.length, NAME_MAX)
        if (end < name.length && Character.isSurrogatePair(name[end - 1], name[end])) end--
        return name.substring(0, end).trimEnd().ifEmpty { null }
    }

    fun lines(
        to: String?, body: String, from: String?,
        dear: (String) -> String, signed: (String) -> String
    ) = CardLines(cleanName(to)?.let(dear), body, cleanName(from)?.let(signed))
}
