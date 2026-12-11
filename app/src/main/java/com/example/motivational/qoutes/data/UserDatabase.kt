package com.example.motivational.qoutes.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

/** A saved quote. It keeps its own copy of the words so it survives changes to the library. */
@Entity(tableName = "favourites")
data class Favourite(
    @PrimaryKey val id: Long,
    val text: String,
    val author: String,
    val work: String,
    val topics: String,
    val addedAt: Long,
) {
    fun toQuote() = Quote(
        num = 0,
        id = id,
        text = text,
        author = author,
        work = work,
        topics = topics,
        popularity = 0.0,
        daily = 0,
        rights = Quote.RIGHTS_UNKNOWN,
    )

    companion object {
        fun of(quote: Quote, addedAt: Long) = Favourite(
            quote.id, quote.text, quote.author, quote.work, quote.topics, addedAt
        )
    }
}

@Dao
interface FavouriteDao {
    @Query("SELECT * FROM favourites ORDER BY addedAt DESC, id ASC")
    suspend fun all(): List<Favourite>

    @Query("SELECT * FROM favourites WHERE id = :id")
    suspend fun byId(id: Long): Favourite?

    @Query("SELECT id FROM favourites")
    suspend fun ids(): List<Long>

    /** Row ids, -1 for the ones that were there already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(favourites: List<Favourite>): List<Long>

    @Query("DELETE FROM favourites WHERE id = :id")
    suspend fun remove(id: Long)

    @Query("UPDATE favourites SET text = :text, author = :author WHERE id = :id")
    suspend fun change(id: Long, text: String, author: String)
}

/** A named group of favourites. */
@Entity(tableName = "collections")
data class QuoteCollection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

/** A favourite filed in a collection. It goes when either of the two goes. */
@Entity(
    tableName = "collection_quotes",
    primaryKeys = ["collectionId", "quoteId"],
    foreignKeys = [
        ForeignKey(
            entity = QuoteCollection::class, parentColumns = ["id"], childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Favourite::class, parentColumns = ["id"], childColumns = ["quoteId"],
            onDelete = ForeignKey.CASCADE
        ),
    ],
    indices = [Index("quoteId")],
)
data class CollectionQuote(val collectionId: Long, val quoteId: Long, val addedAt: Long)

data class CollectionSummary(val id: Long, val name: String, val size: Int)

@Dao
interface CollectionDao {
    @Query(
        """
        SELECT c.id, c.name, COUNT(q.quoteId) AS size
        FROM collections c LEFT JOIN collection_quotes q ON q.collectionId = c.id
        GROUP BY c.id ORDER BY c.createdAt ASC, c.id ASC
        """
    )
    suspend fun all(): List<CollectionSummary>

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun byId(id: Long): QuoteCollection?

    @Insert
    suspend fun add(collection: QuoteCollection): Long

    @Query("UPDATE collections SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        """
        SELECT f.* FROM favourites f JOIN collection_quotes q ON q.quoteId = f.id
        WHERE q.collectionId = :id ORDER BY q.addedAt DESC, f.id ASC
        """
    )
    suspend fun quotes(id: Long): List<Favourite>

    @Query("SELECT * FROM collection_quotes WHERE quoteId = :quoteId")
    suspend fun holding(quoteId: Long): List<CollectionQuote>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun put(rows: List<CollectionQuote>)

    @Query("DELETE FROM collection_quotes WHERE collectionId = :id AND quoteId = :quoteId")
    suspend fun take(id: Long, quoteId: Long)
}

/** Words someone wrote themself in the studio. */
@Entity(tableName = "own_quotes")
data class OwnQuote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    /** The name under the words, often empty. */
    val author: String,
    val createdAt: Long,
) {
    /** The id is negative, so it can never be taken for a quote of the library. */
    fun toQuote() = Quote(
        num = 0,
        id = -id,
        text = text,
        author = author,
        work = "",
        topics = "",
        popularity = 0.0,
        daily = 0,
        rights = Quote.RIGHTS_UNKNOWN,
    )
}

@Dao
interface OwnQuoteDao {
    @Query("SELECT * FROM own_quotes ORDER BY createdAt DESC, id DESC")
    suspend fun all(): List<OwnQuote>

    @Query("SELECT * FROM own_quotes WHERE id = :id")
    suspend fun byId(id: Long): OwnQuote?

    @Query("SELECT COUNT(*) FROM own_quotes")
    suspend fun count(): Int

    @Insert
    suspend fun add(quote: OwnQuote): Long

    @Query("UPDATE own_quotes SET text = :text, author = :author WHERE id = :id")
    suspend fun change(id: Long, text: String, author: String)

    @Query("DELETE FROM own_quotes WHERE id = :id")
    suspend fun delete(id: Long)
}

/** The last day a quote was on screen, so the feed can show new ones first. */
@Entity(tableName = "seen")
data class SeenQuote(@PrimaryKey val id: Long, val day: Long)

/** What happened on one day, for the streak and the weekly recap. [day] counts from 1970. */
@Entity(tableName = "days")
data class DayLog(
    @PrimaryKey val day: Long,
    val read: Int = 0,
    val saved: Int = 0,
    val shared: Int = 0,
)

@Dao
interface HabitDao {
    @Query("SELECT * FROM seen")
    suspend fun seen(): List<SeenQuote>

    @Query("SELECT day FROM seen WHERE id = :id")
    suspend fun seenOn(id: Long): Long?

    @Upsert
    suspend fun see(quote: SeenQuote)

    @Query("SELECT * FROM days WHERE day BETWEEN :from AND :to ORDER BY day ASC")
    suspend fun days(from: Long, to: Long): List<DayLog>

    @Query("SELECT day FROM days WHERE read > 0")
    suspend fun daysRead(): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun start(day: DayLog)

    @Query(
        """
        UPDATE days SET read = read + :read, saved = MAX(0, saved + :saved), shared = shared + :shared
        WHERE day = :day
        """
    )
    suspend fun add(day: Long, read: Int, saved: Int, shared: Int)

    @Transaction
    suspend fun count(day: Long, read: Int = 0, saved: Int = 0, shared: Int = 0) {
        start(DayLog(day))
        add(day, read, saved, shared)
    }

    /** True when this quote was new today; looking at it again the same day does not count twice. */
    @Transaction
    suspend fun read(id: Long, day: Long): Boolean {
        if (seenOn(id) == day) return false
        see(SeenQuote(id, day))
        count(day, read = 1)
        return true
    }
}

/**
 * Everything the user made. It is included in Auto Backup and must never be wiped, so there is
 * no destructive fallback here: every version bump needs a real migration.
 */
@Database(
    entities = [
        Favourite::class, QuoteCollection::class, CollectionQuote::class, SeenQuote::class, DayLog::class,
        OwnQuote::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun favourites(): FavouriteDao
    abstract fun collections(): CollectionDao
    abstract fun habits(): HabitDao
    abstract fun ownQuotes(): OwnQuoteDao

    companion object {
        const val NAME = "user.db"

        @Volatile
        private var instance: UserDatabase? = null

        fun get(context: Context): UserDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, UserDatabase::class.java, NAME
            )
                // One file instead of a write-ahead log, so a backup is always complete.
                .setJournalMode(JournalMode.TRUNCATE)
                .build()
                .also { instance = it }
        }
    }
}
