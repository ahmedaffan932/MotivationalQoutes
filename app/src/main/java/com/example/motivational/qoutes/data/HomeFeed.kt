package com.example.motivational.qoutes.data

import kotlin.random.Random

/** Decides the order of the home feed. Works on ids only, so it is fast and easy to test. */
object HomeFeed {
    /** Used until someone has chosen topics. */
    val DEFAULT_TOPICS = listOf(
        "motivation", "success", "positive", "happiness", "courage", "hope", "strength", "dreams",
        "affirmations",
    )

    /** Quotes are shuffled only among their neighbours, so the best ones still come early. */
    private const val SHUFFLE_WINDOW = 30

    /**
     * New quotes first, one topic after the other. When the chosen topics have nothing new left, new
     * ones from [others] follow, and only then the ones seen before, longest ago first.
     *
     * @param topics the quotes of each chosen topic, best first
     * @param seen quote id to the day it was last on screen
     * @param held positions in the daily pool that belong to the coming days and are kept for them
     */
    fun order(
        topics: List<List<FeedRow>>,
        others: List<List<FeedRow>>,
        seen: Map<Long, Long>,
        held: Set<Int>,
        random: Random,
    ): List<Long> {
        fun fresh(lists: List<List<FeedRow>>) = takeTurns(
            lists.map { rows ->
                rows.filter { it.id !in seen && it.daily !in held }
                    .chunked(SHUFFLE_WINDOW).flatMap { it.shuffled(random) }
            }
        )

        val chosen = separateAuthors(fresh(topics))
        val rest = separateAuthors(fresh(others))
        val old = topics.flatten().filter { it.id in seen }.sortedBy { seen.getValue(it.id) }
        return (chosen + rest + old).map { it.id }.distinct()
    }

    /** One from each list in turn; a quote that belongs to two topics appears once. */
    private fun takeTurns(lists: List<List<FeedRow>>): List<FeedRow> {
        val used = HashSet<Long>()
        val result = ArrayList<FeedRow>()
        for (i in 0 until (lists.maxOfOrNull { it.size } ?: 0)) {
            for (list in lists) {
                val row = list.getOrNull(i) ?: continue
                if (used.add(row.id)) result.add(row)
            }
        }
        return result
    }

    /** Avoids the same author twice in a row where the next few quotes allow it. */
    private fun separateAuthors(rows: List<FeedRow>): List<FeedRow> {
        val result = rows.toMutableList()
        for (i in 1 until result.size) {
            if (result[i].author != result[i - 1].author) continue
            val other = (i + 1..minOf(i + 8, result.lastIndex))
                .firstOrNull { result[it].author != result[i - 1].author } ?: continue
            result.add(i, result.removeAt(other))
        }
        return result
    }
}
