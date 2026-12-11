package com.example.motivational.qoutes

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.motivational.qoutes.data.LegacyFavourites
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteDatabase
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.data.Topics
import com.example.motivational.qoutes.data.UserDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Opens the real bundled library through Room, which checks the file against Quote.kt. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class LibraryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var library: QuoteDatabase
    private lateinit var user: UserDatabase
    private lateinit var repository: QuoteRepository

    @Before
    fun open() {
        library = Room.databaseBuilder(context, QuoteDatabase::class.java, QuoteDatabase.NAME)
            .createFromAsset("databases/${QuoteDatabase.NAME}")
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries().build()
        user = Room.inMemoryDatabaseBuilder(context, UserDatabase::class.java)
            .allowMainThreadQueries().build()
        repository = QuoteRepository(context, { library.quotes() }, { user })
    }

    @After
    fun close() {
        library.close()
        user.close()
    }

    @Test
    fun `every topic on the home screen has enough quotes`() = runBlocking {
        Topics.all.forEach { topic ->
            val quotes = repository.byTopic(topic.slug)
            assertTrue("${topic.slug} has ${quotes.size}", quotes.size >= 50)
            assertTrue(quotes.all { topic.slug in it.topics.split(' ') })
        }
        assertTrue(repository.byTopic("motivation").size > 300)
    }

    @Test
    fun `topics list the most popular first`() = runBlocking {
        val popularity = repository.byTopic("hope").map { it.popularity }
        assertEquals(popularity.sortedDescending(), popularity)
    }

    @Test
    fun `search finds words, authors and topics in any case`() = runBlocking {
        assertTrue(repository.search("LOVE").size == 200)
        assertTrue(repository.search("emerson").any { it.author == "Ralph Waldo Emerson" })
        assertTrue(repository.search("great hopes").any { it.text == "Great hopes make great men." })
        assertTrue(repository.search("don't cry").isNotEmpty())
        assertTrue("topic", repository.search("gratitude").isNotEmpty())
        listOf("\"", "*", "(", "-", "a AND", "NEAR/2 x", "topics:", "'; DROP TABLE quotes; --").forEach {
            repository.search(it) // must not throw
        }
        assertEquals(emptyList<Quote>(), repository.search("zzxxqqj"))
    }

    @Test
    fun `today is six curated public domain quotes with an author`() = runBlocking {
        val start = LocalDate.of(2026, 11, 24)
        val seen = mutableSetOf<Long>()
        repeat(60) { day ->
            val quotes = repository.today(start.plusDays(day.toLong()))
            assertEquals(6, quotes.size)
            quotes.forEach {
                assertEquals(Quote.RIGHTS_PUBLIC_DOMAIN, it.rights)
                assertTrue(it.author.isNotBlank())
                assertTrue(it.text.length <= 180)
                assertTrue("repeat within 60 days: ${it.text}", seen.add(it.id))
            }
        }
        assertEquals(repository.today(start), repository.today(start))
    }

    @Test
    fun `known wrong credits are gone but the words stay`() = runBlocking {
        val quote = repository.byId(QuoteIds.idOf("And in the end it is not the years in your life that count, it's the life in your years."))
        assertEquals("", quote?.author)
    }

    /** The answers to Play's age rating questionnaire say No to all of these. */
    @Test
    fun `no quote needs an older age rating`() {
        val words = Regex(
            "\\b(hell|damn\\w*|sex\\w*|naked|lust|drugs?|cocaine|alcohol\\w*|beer|wines?|drunk\\w*|cigar\\w*" +
                "|tobacco|murder\\w*|tortur\\w*|suicid\\w*|gambl\\w*)\\b", RegexOption.IGNORE_CASE
        )
        val found = mutableListOf<String>()
        var all = 0
        library.openHelper.readableDatabase.query("SELECT text || ' / ' || work FROM quotes").use { rows ->
            while (rows.moveToNext()) {
                all++
                val text = rows.getString(0)
                if (words.containsMatchIn(text)) found += text
            }
        }
        assertEquals(10_000, all)
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `every topic has enough for the home feed, reviewed ones first`() = runBlocking {
        for (topic in Topics.all) {
            val rows = library.quotes().feedRows("topics:${topic.slug}", 600)
            assertTrue("${topic.slug} has ${rows.size}", rows.size >= 20)
            assertTrue(topic.slug == "affirmations" || rows.all { it.author.isNotBlank() })
            val reviewed = rows.takeWhile { it.daily > 0 }.size
            assertTrue(topic.slug, rows.drop(reviewed).none { it.daily > 0 })
        }
        assertEquals(448, library.quotes().dailyPoolSize())
    }

    /** Room has to throw the old copy away and unpack the new one, as it does after an app update. */
    @Test
    fun `a library from an earlier version is replaced`() = runBlocking {
        library.close()
        val file = context.getDatabasePath(QuoteDatabase.NAME)
        context.deleteDatabase(QuoteDatabase.NAME)
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL("CREATE TABLE quotes (num INTEGER PRIMARY KEY, text TEXT)")
            old.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            old.execSQL("INSERT INTO room_master_table VALUES(42, 'old')")
            old.version = 1
        }
        val updated = QuoteDatabase.build(context)
        try {
            assertEquals(448, updated.quotes().dailyPoolSize())
            assertTrue(updated.quotes().match("topics:hope", 10).size == 10)
        } finally {
            updated.close()
        }
    }

    /** What is left when the copy fails during an update, or after Android replaced a damaged file. */
    @Test
    fun `an empty library is unpacked again`() = runBlocking {
        library.close()
        context.deleteDatabase(QuoteDatabase.NAME)
        Room.databaseBuilder(context, QuoteDatabase::class.java, QuoteDatabase.NAME).build().run {
            assertEquals(0, quotes().dailyPoolSize())
            close()
        }
        val healed = QuoteDatabase.open(context) { QuoteDatabase.build(context) }
        try {
            assertEquals(448, healed.quotes().dailyPoolSize())
            assertFalse(QuoteDatabase.isMissing)
        } finally {
            healed.close()
        }
    }

    @Test
    fun `without space the app opens with nothing in it and cleans up`() = runBlocking {
        library.close()
        val leftover = File(context.cacheDir, "room-copy-helper123.tmp").apply { writeText("half a library") }
        val source = File(context.cacheDir, "gone.db")
        val opened = QuoteDatabase.open(context) {
            // A copy that cannot be made, as Room reports it when there is no space.
            Room.databaseBuilder(context, QuoteDatabase::class.java, QuoteDatabase.NAME)
                .createFromFile(source).build()
        }
        try {
            assertTrue(QuoteDatabase.isMissing)
            assertEquals(0, opened.quotes().dailyPoolSize())
            assertEquals(emptyList<Quote>(), opened.quotes().match("topics:hope", 10))
            assertFalse(leftover.exists())
        } finally {
            opened.close()
            QuoteDatabase.retryIfMissing()
        }
        assertFalse("ready to try again", QuoteDatabase.isMissing)
    }

    @Test
    fun `affirmations are our own and credit nobody`() = runBlocking {
        val quotes = repository.byTopic("affirmations")
        assertTrue("${quotes.size}", quotes.size >= 140)
        for (quote in quotes) {
            assertEquals(Quote.RIGHTS_OWN, quote.rights)
            assertEquals("", quote.author)
            assertEquals(0, quote.daily)
        }
    }

    @Test
    fun `nobody but the old writers has more than a handful`() {
        library.query(
            "SELECT author, COUNT(*) FROM quotes WHERE rights = 0 AND author <> '' GROUP BY author HAVING COUNT(*) > 15", null
        ).use { assertEquals(0, it.count) }
    }

    @Test
    fun `the library is clean`() {
        library.query("SELECT COUNT(*), MAX(LENGTH(text)), SUM(text = ''), SUM(author LIKE '%,  %') FROM quotes", null).use {
            it.moveToFirst()
            assertEquals(10_000, it.getInt(0))
            assertTrue(it.getInt(1) <= 600)
            assertEquals(0, it.getInt(2))
            assertEquals(0, it.getInt(3))
        }
    }

    @Test
    fun `favourites are saved, listed newest first and removed`() = runBlocking {
        val (first, second) = repository.byTopic("peace")
        repository.setFavourite(first, true)
        Thread.sleep(5)
        repository.setFavourite(second, true)
        repository.setFavourite(second, true)
        assertEquals(listOf(second.id, first.id), repository.favourites().map { it.id })
        repository.setFavourite(first, false)
        assertEquals(setOf(second.id), repository.favouriteIds())
    }

    // --- updating from 2.0.2 and earlier ------------------------------------------------------

    private fun oldLibrary(rows: List<Triple<String, String, Int>>) {
        val file = context.getDatabasePath(LegacyFavourites.DB_NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE IF NOT EXISTS `quots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `Author` TEXT NOT NULL, `Category` TEXT NOT NULL, `Popularity` REAL NOT NULL, `Quote` TEXT NOT NULL, `Tags` TEXT NOT NULL, `isFav` INTEGER NOT NULL, `wall` INTEGER NOT NULL)")
            rows.forEach { (text, author, favourite) ->
                db.execSQL(
                    "INSERT INTO quots(Author, Category, Popularity, Quote, Tags, isFav, wall) VALUES(?, 'Life', 0.1, ?, '[]', ?, 3)",
                    arrayOf(author, text, favourite)
                )
            }
        }
        File(context.filesDir, "quotes.json").writeText("[]")
    }

    @Test
    fun `favourites from the old app come across and the old files go`() = runBlocking {
        oldLibrary(
            listOf(
                Triple("Great hopes make great men.", "Thomas Fuller", 1),
                Triple("Not a favourite.", "Nobody", 0),
                Triple("A line the new library dropped, damn it to hell you bastard.", "Someone,  Some Book", 1),
            )
        )
        val favourites = repository.favourites()
        assertEquals(2, favourites.size)
        val known = favourites.first { it.text == "Great hopes make great men." }
        assertEquals(library.quotes().byId(known.id)?.topics, known.topics)
        val dropped = favourites.first { it.author == "Someone" }
        assertEquals("Some Book", dropped.work)
        assertEquals("A line the new library dropped, damn it to hell you bastard.", dropped.text)
        assertNotNull("opens from a notification too", repository.byId(dropped.id))

        assertFalse(LegacyFavourites.exists(context))
        assertFalse(File(context.filesDir, "quotes.json").exists())
        assertEquals("runs once", 2, repository.favourites().size)
    }

    /** Room kept the old library in write-ahead mode, so the newest favourites can still be in the -wal file. */
    @Test
    fun `favourites not yet written to the main file come across too`() = runBlocking {
        val source = File(context.cacheDir, "old.db")
        val db = SQLiteDatabase.openOrCreateDatabase(source, null)
        db.enableWriteAheadLogging()
        db.rawQuery("PRAGMA wal_autocheckpoint=0", null).use { it.moveToFirst() }
        db.execSQL("CREATE TABLE `quots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `Author` TEXT NOT NULL, `Category` TEXT NOT NULL, `Popularity` REAL NOT NULL, `Quote` TEXT NOT NULL, `Tags` TEXT NOT NULL, `isFav` INTEGER NOT NULL, `wall` INTEGER NOT NULL)")
        db.execSQL("INSERT INTO quots(Author, Category, Popularity, Quote, Tags, isFav, wall) VALUES('Thomas Fuller', '', 0.1, 'Great hopes make great men.', '[]', 1, 3)")
        // Copy both files while the database is still open, as if the app had been killed.
        val target = context.getDatabasePath(LegacyFavourites.DB_NAME).apply { parentFile?.mkdirs() }
        source.copyTo(target, overwrite = true)
        File(source.path + "-wal").let { assertTrue(it.length() > 0); it.copyTo(File(target.path + "-wal"), overwrite = true) }
        db.close()

        assertEquals(listOf("Great hopes make great men."), repository.favourites().map { it.text })
        assertFalse(LegacyFavourites.exists(context))
        assertFalse(File(target.path + "-wal").exists())
    }

    @Test
    fun `the same quote saved twice in the old app becomes one favourite`() = runBlocking {
        oldLibrary(List(3) { Triple("Great hopes make great men.", "Thomas Fuller", 1) })
        assertEquals(1, repository.favourites().size)
    }

    @Test
    fun `an unreadable old library is kept and does not break the app`() = runBlocking {
        val file = context.getDatabasePath(LegacyFavourites.DB_NAME).apply { parentFile?.mkdirs() }
        file.writeText("this is not a database, ".repeat(400))
        assertEquals(emptyList<Quote>(), repository.favourites())
        assertTrue("left for the next launch", file.exists())
    }
}
