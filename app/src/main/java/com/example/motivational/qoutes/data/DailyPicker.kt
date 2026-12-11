package com.example.motivational.qoutes.data

/** Chooses which quotes of the curated pool belong to a day. Same day and install, same quotes. */
object DailyPicker {
    const val PER_DAY = 6

    /** Positions are 1-based, like [Quote.daily]. Days never overlap until the pool runs out. */
    fun positions(epochDay: Long, poolSize: Int, offset: Int, count: Int = PER_DAY): List<Int> {
        if (poolSize <= 0) return emptyList()
        val first = epochDay * PER_DAY + offset
        return (0 until minOf(count, poolSize)).map {
            Math.floorMod(first + it, poolSize.toLong()).toInt() + 1
        }
    }
}
