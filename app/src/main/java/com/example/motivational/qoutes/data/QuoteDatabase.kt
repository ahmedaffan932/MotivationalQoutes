package com.example.motivational.qoutes.data

import android.content.Context
import android.util.Log
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/** Just enough of a quote to decide where it goes in the home feed. */
data class FeedRow(val id: Long, val author: String, val daily: Int)

@Dao
interface QuoteDao {
    @Query("SELECT * FROM quotes WHERE id = :id")
    suspend fun byId(id: Long): Quote?

    @Query("SELECT * FROM quotes WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<Quote>

    @Query("SELECT COALESCE(MAX(daily), 0) FROM quotes")
    suspend fun dailyPoolSize(): Int

    @Query("SELECT * FROM quotes WHERE daily IN (:positions)")
    suspend fun daily(positions: List<Int>): List<Quote>

    @Query(
        """
        SELECT * FROM quotes
        WHERE num IN (SELECT rowid FROM quotes_fts WHERE quotes_fts MATCH :match)
        ORDER BY popularity DESC, num ASC LIMIT :limit
        """
    )
    suspend fun match(match: String, limit: Int): List<Quote>

    /** What suits the home feed: quotes a person reviewed first, then the most popular. */
    @Query(
        """
        SELECT id, author, daily FROM quotes
        WHERE num IN (SELECT rowid FROM quotes_fts WHERE quotes_fts MATCH :match) AND feed > 0
        ORDER BY feed DESC, popularity DESC, num ASC LIMIT :limit
        """
    )
    suspend fun feedRows(match: String, limit: Int): List<FeedRow>
}

/**
 * The bundled, read-only library. It ships prebuilt in assets/databases/quotes.db, made by
 * tools/quotes/build_quotes.py. Nothing the user creates is stored here, so a new version
 * simply replaces the file: raise the version whenever the bundled file changes.
 */
@Database(entities = [Quote::class, QuoteFts::class], version = 5, exportSchema = true)
abstract class QuoteDatabase : RoomDatabase() {
    abstract fun quotes(): QuoteDao

    internal fun hasQuotes(): Boolean =
        openHelper.readableDatabase.query("SELECT 1 FROM quotes LIMIT 1").use { it.moveToFirst() }

    companion object {
        const val NAME = "quotes.db"
        private const val TAG = "QuoteDatabase"

        @Volatile
        private var instance: QuoteDatabase? = null

        /** True while there was no space to unpack the library, and an empty one stands in for it. */
        @Volatile
        var isMissing = false
            private set

        /** The first call unpacks the library, so never call this on the main thread. */
        fun get(context: Context): QuoteDatabase = instance ?: synchronized(this) {
            instance ?: context.applicationContext.let { app -> open(app) { build(app) } }
                .also { instance = it }
        }

        /** Tries again, in case someone made space in the meantime. */
        fun retryIfMissing() = synchronized(this) {
            if (isMissing) {
                instance = null
                isMissing = false
            }
        }

        /**
         * Room does not notice when the copy failed during an update because the phone is full, or when
         * Android replaced a damaged file: it goes on with an empty library, for good. So look, and if
         * there is nothing in it unpack it again.
         */
        internal fun open(context: Context, build: () -> QuoteDatabase): QuoteDatabase {
            repeat(2) {
                val database = build()
                try {
                    if (database.hasQuotes()) return database
                    Log.w(TAG, "The library is empty, unpacking it again")
                } catch (e: RuntimeException) {
                    Log.e(TAG, "The library could not be unpacked", e)
                }
                database.close()
                context.deleteDatabase(NAME)
                context.cacheDir.listFiles { file -> file.name.startsWith("room-copy-helper") }
                    ?.forEach { it.delete() }
            }
            isMissing = true
            return Room.inMemoryDatabaseBuilder(context, QuoteDatabase::class.java).build()
        }

        internal fun build(context: Context) =
            Room.databaseBuilder(context, QuoteDatabase::class.java, NAME)
                .createFromAsset("databases/$NAME")
                .setJournalMode(JournalMode.TRUNCATE)
                .fallbackToDestructiveMigration()
                .build()
    }
}
