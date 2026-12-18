package com.example.motivational.qoutes.database

import androidx.annotation.Keep
import com.google.gson.Gson
import com.google.gson.JsonParseException

const val SEASON_CATEGORY = "new year"
/** Who a wish is for, or what kind of text it is. Each season row carries exactly one as its tag. */
val GROUPS = listOf(
    "everyone", "family", "friends", "love", "colleagues", "funny", "status", "motivation", "resolutions", "classic"
)
const val BACKGROUND_COUNT = 16

@Keep
data class SeedItem(
    val id: Int = 0,
    val Quote: String? = null,
    val Author: String? = null,
    val Tags: List<String>? = null,
    val Popularity: Double = 0.0,
    val Category: String? = null,
    val wall: Int = -1
) {
    fun toRow() = QuotModel(
        id, requireNotNull(Author), requireNotNull(Category), Popularity,
        requireNotNull(Quote), requireNotNull(Tags), wall = wall
    )
}

data class SeedFile(val version: Int, val items: List<SeedItem>)
data class SeedPlan(val toInsert: List<SeedItem>, val refreshTexts: Boolean)

object SeasonSeed {
    // Gson can supply null even for a missing field or an explicit null array element.
    @Keep
    private data class Document(val version: Int?, val items: List<SeedItem?>?)

    fun parse(json: String): SeedFile {
        val document = Gson().fromJson(json, Document::class.java)
        val version = document?.version ?: throw JsonParseException("Missing seed version")
        val items = document.items ?: throw JsonParseException("Missing seed items")
        return SeedFile(version, items.map { it ?: throw JsonParseException("Null seed item") })
    }

    fun validate(seed: SeedFile): List<String> = buildList {
        if (seed.items.isEmpty()) add("Seed must contain at least one item")
        val ids = mutableSetOf<Int>()
        for (item in seed.items) {
            if (item.id >= 0) add("Expected a negative id: ${item.id}")
            if (!ids.add(item.id)) add("Duplicate id: ${item.id}")
            if (item.Category != SEASON_CATEGORY) add("${item.id}: invalid Category")
            if (item.Quote.isNullOrBlank() || item.Quote.length > 220) add("${item.id}: invalid Quote")
            if (item.Tags?.singleOrNull() !in GROUPS) add("${item.id}: invalid Tags")
            if (item.wall !in 0 until BACKGROUND_COUNT) add("${item.id}: invalid wall")
            if (item.Author == null) add("${item.id}: missing Author")
        }
    }

    fun plan(existingSeedIds: Set<Int>, storedVersion: Int, seed: SeedFile) =
        SeedPlan(seed.items.filter { it.id !in existingSeedIds }, seed.version > storedVersion)
}
