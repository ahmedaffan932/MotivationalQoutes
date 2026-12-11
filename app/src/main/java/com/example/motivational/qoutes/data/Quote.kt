package com.example.motivational.qoutes.data

import android.os.Parcelable
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.parcelize.Parcelize

/**
 * One quote in the bundled library.
 *
 * [num] is only a row number inside one build of the library, so never store it.
 * [id] is derived from the words themselves (see [QuoteIds]) and is what favourites,
 * notifications and shared links use.
 */
@Parcelize
@Entity(
    tableName = "quotes",
    indices = [Index(value = ["id"], unique = true), Index(value = ["daily"])]
)
data class Quote(
    @PrimaryKey val num: Int,
    val id: Long,
    val text: String,
    /** Empty when nobody reliable can be credited. */
    val author: String,
    /** Book, play or speech. Empty when unknown. */
    val work: String,
    /** Topic slugs separated by spaces, most relevant first. */
    val topics: String,
    val popularity: Double,
    /** 1..n position in the pool used for notifications and the home carousel, 0 when excluded. */
    val daily: Int,
    val rights: Int,
    /** How fit it is for the home feed: reviewed by a person, passed the build's rules, or not. */
    val feed: Int = FEED_NO,
) : Parcelable {

    val primaryTopic: String?
        get() = topics.split(' ').firstOrNull { it.isNotEmpty() }

    /** Written in the studio on this phone; nobody else has it. */
    val isOwn: Boolean get() = id < 0

    /** The quote as plain text, the way people paste it into a chat. */
    fun asText(): String =
        if (author.isBlank()) "“$text”" else "“$text”\n— $author"

    companion object {
        const val RIGHTS_UNKNOWN = 0
        const val RIGHTS_PUBLIC_DOMAIN = 1
        const val RIGHTS_OWN = 2
        const val FEED_NO = 0
        const val FEED_YES = 1
        const val FEED_REVIEWED = 2
    }
}

/** Full-text index over [Quote]; `topics:love` lists a topic, bare words search everything. */
@Fts4(contentEntity = Quote::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "quotes_fts")
data class QuoteFts(
    val text: String,
    val author: String,
    val work: String,
    val topics: String,
)
