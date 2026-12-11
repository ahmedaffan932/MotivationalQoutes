package com.example.motivational.qoutes.data

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.room.withTransaction
import com.example.motivational.qoutes.utils.Events
import com.example.motivational.qoutes.utils.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** The only way screens, reminders, the widget and sharing get at quotes. Safe to call from any thread. */
class QuoteRepository internal constructor(
    private val app: Context,
    private val library: () -> QuoteDao,
    private val user: () -> UserDatabase,
) {
    private val prefs = Prefs.get(app)
    private val importLock = Mutex()

    // --- the library --------------------------------------------------------------------------

    /** Today's quotes: first in the home feed, and the reminder slots and widget in the same order. */
    suspend fun today(date: LocalDate = LocalDate.now()): List<Quote> = io {
        val positions = DailyPicker.positions(
            date.toEpochDay(), library().dailyPoolSize(), prefs.dailyOffset
        )
        val found = library().daily(positions).associateBy { it.daily }
        positions.mapNotNull(found::get)
    }

    suspend fun byTopic(slug: String): List<Quote> = io {
        library().match(SearchQuery.topic(slug), FEED_LIMIT)
    }

    suspend fun search(input: String): List<Quote> = io {
        SearchQuery.toMatch(input)?.let { library().match(it, SEARCH_LIMIT) }.orEmpty()
    }

    /** Falls back to favourites, so a saved quote opens even after it left the library. */
    suspend fun byId(id: Long): Quote? = io {
        val found = if (id < 0) user().ownQuotes().byId(-id)?.toQuote() else library().byId(id)
        found ?: user().favourites().byId(id)?.toQuote()
    }

    /** In the order asked for; ids that are not in the library are left out. */
    suspend fun byIds(ids: List<Long>): List<Quote> = io {
        val found = ids.chunked(SQL_LIMIT).flatMap { library().byIds(it) }.associateBy { it.id }
        ids.mapNotNull(found::get)
    }

    // --- the home feed ------------------------------------------------------------------------

    /** Those of today's quotes that have not been on screen yet. */
    suspend fun unseenToday(date: LocalDate = LocalDate.now()): List<Quote> = io {
        today(date).filter { user().habits().seenOn(it.id) == null }
    }

    /** What comes after today's quotes, as ids, because it can be thousands. */
    suspend fun homeFeed(date: LocalDate = LocalDate.now()): List<Long> = io {
        val chosen = prefs.topics.ifEmpty { HomeFeed.DEFAULT_TOPICS }
        suspend fun rows(slugs: List<String>) =
            slugs.map { library().feedRows(SearchQuery.topic(it), FEED_ROWS) }
        val coming = DailyPicker.positions(
            date.toEpochDay(), library().dailyPoolSize(), prefs.dailyOffset, HELD_DAYS * DailyPicker.PER_DAY
        )
        HomeFeed.order(
            topics = rows(chosen),
            others = rows(HomeFeed.DEFAULT_TOPICS - chosen.toSet()),
            seen = user().habits().seen().associate { it.id to it.day },
            held = coming.toSet(),
            random = Random(date.toEpochDay() * 31 + prefs.dailyOffset),
        )
    }

    /** This week's fifty: reviewed quotes first, the same for everybody, another choice next time. */
    suspend fun weekTheme(date: LocalDate = LocalDate.now()): List<Quote> = io {
        val rows = library().feedRows(SearchQuery.topic(WeekTheme.slugFor(date)), FEED_ROWS)
        val (reviewed, others) = rows.partition { it.daily > 0 }
        val random = Random(Week.startOf(date).toEpochDay())
        val best = others.take(WeekTheme.SIZE * 2)
        val picked = byIds((reviewed.shuffled(random) + best.shuffled(random)).take(WeekTheme.SIZE).map { it.id })
        // Some subjects have fewer than fifty that suit the feed.
        val more = if (picked.size < WeekTheme.SIZE) byTopic(WeekTheme.slugFor(date)) else emptyList()
        (picked + more).distinctBy { it.id }.take(WeekTheme.SIZE)
    }

    // --- favourites and collections -----------------------------------------------------------

    suspend fun favourites(): List<Quote> = io {
        importOldFavourites()
        user().favourites().all().map { it.toQuote() }
    }

    suspend fun favouriteIds(): Set<Long> = io {
        importOldFavourites()
        user().favourites().ids().toSet()
    }

    suspend fun setFavourite(quote: Quote, favourite: Boolean) {
        if (favourite) addFavourite(quote) else removeFavourite(quote.id)
    }

    suspend fun addFavourite(quote: Quote) = io {
        importOldFavourites()
        val now = System.currentTimeMillis()
        val added = user().favourites().add(listOf(Favourite.of(quote, now))).single() != -1L
        if (!added) return@io
        user().habits().count(LocalDate.now().toEpochDay(), saved = 1)
        Events.log(app, Events.FAVOURITE_ADD, "quote_id" to QuoteIds.label(quote.id))
    }

    /** Returns what [restore] needs to undo it, or null when it was not a favourite. */
    suspend fun removeFavourite(id: Long): Removed? = io {
        importOldFavourites()
        val favourite = user().favourites().byId(id) ?: return@io null
        val removed = Removed(favourite, user().collections().holding(id))
        user().favourites().remove(id)
        countSaved(favourite, -1)
        Events.log(app, Events.FAVOURITE_REMOVE, "quote_id" to QuoteIds.label(id))
        removed
    }

    suspend fun restore(removed: Removed) = io {
        user().withTransaction {
            user().favourites().add(listOf(removed.favourite))
            // A collection could have been deleted in the meantime.
            user().collections().put(
                removed.filed.filter { user().collections().byId(it.collectionId) != null }
            )
        }
        countSaved(removed.favourite, 1)
    }

    suspend fun collections(): List<CollectionSummary> = io { user().collections().all() }

    suspend fun collection(id: Long): QuoteCollection? = io { user().collections().byId(id) }

    suspend fun createCollection(name: String): Long = io {
        user().collections().add(QuoteCollection(name = name, createdAt = System.currentTimeMillis()))
            .also { Events.log(app, Events.COLLECTION_NEW) }
    }

    suspend fun renameCollection(id: Long, name: String) = io { user().collections().rename(id, name) }

    /** The quotes in it stay favourites. */
    suspend fun deleteCollection(id: Long) = io { user().collections().delete(id) }

    suspend fun collectionQuotes(id: Long): List<Quote> = io {
        user().collections().quotes(id).map { it.toQuote() }
    }

    suspend fun collectionsHolding(quoteId: Long): Set<Long> = io {
        user().collections().holding(quoteId).map { it.collectionId }.toSet()
    }

    /** Filing a quote also saves it; taking it out of a collection leaves it saved. */
    suspend fun file(quote: Quote, collectionId: Long, inside: Boolean) = io {
        if (inside) {
            addFavourite(quote)
            user().collections().put(
                listOf(CollectionQuote(collectionId, quote.id, System.currentTimeMillis()))
            )
            Events.log(app, Events.COLLECTION_ADD, "quote_id" to QuoteIds.label(quote.id))
        } else {
            user().collections().take(collectionId, quote.id)
        }
    }

    // --- the studio ---------------------------------------------------------------------------

    suspend fun ownQuotes(): List<Quote> = io { user().ownQuotes().all().map { it.toQuote() } }

    suspend fun ownQuoteCount(): Int = io { user().ownQuotes().count() }

    /** Keeps new words, or changes the ones with this [id]. Returns the id to open them with. */
    suspend fun saveOwn(text: String, author: String, id: Long? = null): Long = io {
        if (id == null) {
            Events.log(app, Events.STUDIO_SAVE)
            -user().ownQuotes().add(
                OwnQuote(text = text, author = author, createdAt = System.currentTimeMillis())
            )
        } else {
            user().withTransaction {
                user().ownQuotes().change(-id, text, author)
                user().favourites().change(id, text, author) // if it was saved as a favourite too
            }
            id
        }
    }

    /** Returns what [restoreOwn] needs, or null when it was gone already. */
    suspend fun deleteOwn(id: Long): OwnQuote? = io {
        val quote = user().ownQuotes().byId(-id) ?: return@io null
        user().ownQuotes().delete(quote.id)
        quote
    }

    suspend fun restoreOwn(quote: OwnQuote) = io { user().ownQuotes().add(quote) }

    // --- reading, the streak and the week -----------------------------------------------------

    /** Returns the new streak when this was the first quote read today, otherwise null. */
    suspend fun markRead(quote: Quote, date: LocalDate = LocalDate.now()): Streak? = io {
        val day = date.toEpochDay()
        ifThereIsSpace {
            val firstToday = user().habits().days(day, day).none { it.read > 0 }
            val counted = user().habits().read(quote.id, day)
            if (firstToday && counted) streak(date) else null
        }
    }

    suspend fun markShared(date: LocalDate = LocalDate.now()) {
        io { ifThereIsSpace { user().habits().count(date.toEpochDay(), shared = 1) } }
    }

    /** Counting happens on every swipe. On a phone without free space it must not stop the reading. */
    private suspend fun <T> ifThereIsSpace(block: suspend () -> T): T? = try {
        block()
    } catch (e: SQLiteException) {
        Log.w("QuoteRepository", "Could not count this", e)
        null
    }

    suspend fun streak(date: LocalDate = LocalDate.now()): Streak = io {
        Streak.of(user().habits().daysRead(), date.toEpochDay())
    }

    suspend fun week(date: LocalDate = LocalDate.now()): Week = io {
        val start = Week.startOf(date)
        val days = user().habits().days(start.toEpochDay(), date.toEpochDay())
        Week(start, date, days.associateBy { LocalDate.ofEpochDay(it.day) }, streak(date))
    }

    /** The quote is the last one saved this week that fits a card, or else today's. */
    suspend fun recap(date: LocalDate = LocalDate.now()): Recap? = io {
        val week = week(date)
        val quote = favouritesSince(week.start).firstOrNull { it.text.length <= RECAP_MAX_LENGTH }?.toQuote()
            ?: today(date).firstOrNull()
        quote?.let { Recap(week, it) }
    }

    private suspend fun favouritesSince(start: LocalDate): List<Favourite> {
        importOldFavourites()
        val from = start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return user().favourites().all().filter { it.addedAt >= from }
    }

    /** Only today's number is corrected; a week that has been looked at does not change later. */
    private suspend fun countSaved(favourite: Favourite, change: Int) {
        val day = Instant.ofEpochMilli(favourite.addedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        if (day == LocalDate.now()) user().habits().count(day.toEpochDay(), saved = change)
    }

    /** Runs once after updating from 2.0.2 or earlier. The old file goes only after the copy is in. */
    private suspend fun importOldFavourites() {
        if (!LegacyFavourites.exists(app)) return
        importLock.withLock {
            if (!LegacyFavourites.exists(app)) return
            val rows = LegacyFavourites.read(app) ?: return
            val now = System.currentTimeMillis()
            val known = byIds(rows.map { QuoteIds.idOf(it.text) }).associateBy { it.id }
            user().favourites().add(rows.mapIndexed { i, row ->
                val id = QuoteIds.idOf(row.text)
                known[id]?.let { Favourite.of(it, now - i) }
                    ?: Favourite(id, row.text, row.author, row.work, row.category, now - i)
            })
            LegacyFavourites.cleanUp(app)
        }
    }

    private suspend fun <T> io(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { block() }

    /** A favourite that was removed, with the collections it was in. */
    class Removed internal constructor(
        internal val favourite: Favourite,
        internal val filed: List<CollectionQuote>,
    )

    companion object {
        private const val FEED_LIMIT = 2000
        private const val SEARCH_LIMIT = 200
        private const val SQL_LIMIT = 500
        private const val FEED_ROWS = 600
        private const val HELD_DAYS = 30
        const val RECAP_MAX_LENGTH = 180

        @Volatile
        private var instance: QuoteRepository? = null

        fun get(context: Context): QuoteRepository = instance ?: synchronized(this) {
            instance ?: context.applicationContext.let { app ->
                QuoteRepository(
                    app,
                    library = { QuoteDatabase.get(app).quotes() },
                    user = { UserDatabase.get(app) },
                )
            }.also { instance = it }
        }
    }
}
