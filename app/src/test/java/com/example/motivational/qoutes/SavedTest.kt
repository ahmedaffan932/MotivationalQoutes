package com.example.motivational.qoutes

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteDatabase
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.data.UserDatabase
import com.example.motivational.qoutes.data.Week
import com.example.motivational.qoutes.data.WeekTheme
import com.example.motivational.qoutes.utils.Prefs
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Collections, what was read, and the update of an existing user's data. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class SavedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = Prefs.get(context)
    private lateinit var library: QuoteDatabase
    private lateinit var user: UserDatabase
    private lateinit var repository: QuoteRepository
    private lateinit var quotes: List<Quote>
    private val today = LocalDate.now()

    @Before
    fun open() = runBlocking {
        library = Room.databaseBuilder(context, QuoteDatabase::class.java, QuoteDatabase.NAME)
            .createFromAsset("databases/${QuoteDatabase.NAME}")
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries().build()
        user = Room.inMemoryDatabaseBuilder(context, UserDatabase::class.java).allowMainThreadQueries().build()
        repository = QuoteRepository(context, { library.quotes() }, { user })
        quotes = repository.byTopic("hope").take(10)
        prefs.topics = emptyList()
    }

    @After
    fun close() {
        library.close()
        user.close()
        prefs.topics = emptyList()
    }

    // --- updating -----------------------------------------------------------------------------

    /** Builds the file exactly as an earlier version made it, from the schema that was shipped. */
    private fun oldFile(version: Int, name: String) {
        val schema = JSONObject(
            File("schemas/com.example.motivational.qoutes.data.UserDatabase/$version.json").readText()
        ).getJSONObject("database")
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (k in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO favourites(id, text, author, work, topics, addedAt) VALUES(7, 'Words', 'Me', '', 'hope', 5)"
            )
            if (version >= 2) db.execSQL("INSERT INTO collections(id, name, createdAt) VALUES(1, 'Mine', 1)")
            db.version = version
        }
    }

    @Test
    fun `saved quotes survive the update from every earlier version`() = runBlocking {
        for (version in 1..2) {
            val name = "user_v$version.db"
            oldFile(version, name)
            val updated = Room.databaseBuilder(context, UserDatabase::class.java, name).allowMainThreadQueries().build()
            try {
                assertEquals("from $version", listOf("Words"), updated.favourites().all().map { it.text })
                assertEquals(if (version == 1) 0 else 1, updated.collections().all().size)
                assertTrue(updated.habits().read(7, 100))
                assertEquals(0, updated.ownQuotes().count())
                assertEquals(3, updated.openHelper.readableDatabase.version)
            } finally {
                updated.close()
            }
        }
    }

    // --- the studio ---------------------------------------------------------------------------

    @Test
    fun `own words can be kept, changed, deleted and brought back`() = runBlocking {
        val id = repository.saveOwn("Do it anyway.", "Me")
        assertTrue(id < 0)
        val quote = checkNotNull(repository.byId(id))
        assertTrue(quote.isOwn)
        assertEquals("“Do it anyway.”\n— Me", quote.asText())

        repository.addFavourite(quote)
        assertEquals(id, repository.saveOwn("Do it anyway, gently.", "", id))
        assertEquals("Do it anyway, gently.", repository.byId(id)?.text)
        assertEquals("the saved copy follows", "Do it anyway, gently.", repository.favourites().single().text)

        val deleted = checkNotNull(repository.deleteOwn(id))
        assertEquals(0, repository.ownQuoteCount())
        assertEquals("still a favourite", id, repository.byId(id)?.id)
        repository.restoreOwn(deleted)
        assertEquals(listOf(id), repository.ownQuotes().map { it.id })
        assertNull(repository.deleteOwn(-999))
    }

    @Test
    fun `own words go into collections like any other`() = runBlocking {
        val quote = checkNotNull(repository.byId(repository.saveOwn("Mine.", "")))
        val collection = repository.createCollection("Mix")
        repository.file(quote, collection, inside = true)
        assertEquals(listOf(quote.id), repository.collectionQuotes(collection).map { it.id })
        assertTrue(repository.collectionQuotes(collection).single().isOwn)
    }

    // --- theme of the week --------------------------------------------------------------------

    @Test
    fun `every week has fifty quotes that fit its theme`() = runBlocking {
        val monday = Week.startOf(today)
        for (week in 0L until 30L) {
            val date = monday.plusWeeks(week)
            val list = repository.weekTheme(date)
            assertEquals("${WeekTheme.slugFor(date)} on $date", WeekTheme.SIZE, list.size)
            assertEquals(list.size, list.map { it.id }.toSet().size)
            assertTrue(list.all { WeekTheme.slugFor(date) in it.topics.split(' ') })
            assertEquals("the same all week", list, repository.weekTheme(date.plusDays(6)))
        }
    }

    // --- collections --------------------------------------------------------------------------

    @Test
    fun `filing a quote saves it too`() = runBlocking {
        val id = repository.createCollection("Hard days")
        repository.file(quotes[0], id, inside = true)
        assertEquals(setOf(quotes[0].id), repository.favouriteIds())
        assertEquals(listOf(quotes[0].id), repository.collectionQuotes(id).map { it.id })
        assertEquals(setOf(id), repository.collectionsHolding(quotes[0].id))
        assertEquals(listOf("Hard days" to 1), repository.collections().map { it.name to it.size })
    }

    @Test
    fun `filing the same quote twice keeps one`() = runBlocking {
        val id = repository.createCollection("Twice")
        repeat(2) { repository.file(quotes[0], id, inside = true) }
        assertEquals(1, repository.collections().single().size)
    }

    @Test
    fun `taking a quote out of a collection leaves it saved`() = runBlocking {
        val id = repository.createCollection("Mine")
        repository.file(quotes[0], id, inside = true)
        repository.file(quotes[0], id, inside = false)
        assertTrue(repository.collectionQuotes(id).isEmpty())
        assertEquals(setOf(quotes[0].id), repository.favouriteIds())
    }

    @Test
    fun `deleting a collection leaves its quotes saved`() = runBlocking {
        val id = repository.createCollection("Going")
        repository.file(quotes[0], id, inside = true)
        repository.deleteCollection(id)
        assertTrue(repository.collections().isEmpty())
        assertNull(repository.collection(id))
        assertEquals(setOf(quotes[0].id), repository.favouriteIds())
    }

    @Test
    fun `removing a favourite takes it out of its collections, and undo puts it back`() = runBlocking {
        val first = repository.createCollection("One")
        val second = repository.createCollection("Two")
        repository.file(quotes[0], first, inside = true)
        repository.file(quotes[0], second, inside = true)
        val removed = checkNotNull(repository.removeFavourite(quotes[0].id))
        assertEquals(listOf(0, 0), repository.collections().map { it.size })
        assertTrue(repository.favouriteIds().isEmpty())

        repository.deleteCollection(second) // gone before undo is tapped
        repository.restore(removed)
        assertEquals(setOf(quotes[0].id), repository.favouriteIds())
        assertEquals(setOf(first), repository.collectionsHolding(quotes[0].id))
        assertNull("nothing to remove", repository.removeFavourite(12345))
    }

    @Test
    fun `collections can be renamed and keep their order`() = runBlocking {
        val first = repository.createCollection("B")
        Thread.sleep(3)
        repository.createCollection("A")
        repository.renameCollection(first, "Z")
        assertEquals(listOf("Z", "A"), repository.collections().map { it.name })
    }

    // --- reading ------------------------------------------------------------------------------

    @Test
    fun `a quote counts once a day and the first one starts the day`() = runBlocking {
        assertEquals(1, repository.markRead(quotes[0], today)?.current)
        assertNull("not the first today", repository.markRead(quotes[1], today))
        assertNull(repository.markRead(quotes[0], today))
        assertEquals(2, repository.week(today).read)
        assertEquals(2, repository.markRead(quotes[0], today.plusDays(1))?.current)
    }

    @Test
    fun `reading goes on when nothing can be written`() = runBlocking {
        user.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER full BEFORE INSERT ON seen BEGIN SELECT RAISE(ABORT, 'database or disk is full'); END"
        )
        assertNull(repository.markRead(quotes[0], today))
        assertEquals(0, repository.week(today).read)
        user.openHelper.writableDatabase.execSQL("DROP TRIGGER full")
        assertEquals(1, repository.markRead(quotes[0], today)?.current)
    }

    @Test
    fun `saving and sharing are counted, and taking a favourite back is too`() = runBlocking {
        repository.addFavourite(quotes[0])
        repository.addFavourite(quotes[0])
        repository.addFavourite(quotes[1])
        repository.removeFavourite(quotes[1].id)
        repository.markShared()
        val week = repository.week()
        assertEquals(1, week.saved)
        assertEquals(1, week.shared)
        assertEquals("saving alone is not reading", 0, week.daysRead)
    }

    @Test
    fun `the recap shows the last quote saved this week that fits`() = runBlocking {
        val todays = repository.today().first()
        assertEquals(todays.id, repository.recap()?.quote?.id)
        val short = quotes.first { it.text.length <= QuoteRepository.RECAP_MAX_LENGTH }
        repository.addFavourite(short)
        Thread.sleep(5)
        repository.addFavourite(quotes[0].copy(id = 1, text = "long ".repeat(60)))
        assertEquals(short.id, repository.recap()?.quote?.id)
    }

    // --- feed ---------------------------------------------------------------------------------

    @Test
    fun `the feed starts with today's quotes that were not seen`() = runBlocking {
        val todays = repository.today()
        assertEquals(todays, repository.unseenToday())
        repository.markRead(todays[0])
        repository.markRead(todays[2])
        assertEquals(listOf(1, 3, 4, 5).map { todays[it].id }, repository.unseenToday().map { it.id })
    }

    @Test
    fun `the feed follows the chosen topics, credits everyone and fits the screen`() = runBlocking {
        prefs.topics = listOf("courage", "kindness")
        val ids = repository.homeFeed()
        val page = repository.byIds(ids.take(100))
        assertEquals(ids.take(100), page.map { it.id })
        for (quote in page) {
            assertTrue(quote.topics.split(' ').any { it == "courage" || it == "kindness" })
            assertTrue(quote.author.isNotBlank() && quote.text.length <= 180)
            assertTrue(quote.feed > Quote.FEED_NO)
        }
        assertTrue("goes on with other topics", ids.size > 1000)
        repository.markRead(page[0])
        assertEquals("seen goes to the very end", page[0].id, repository.homeFeed().last())
    }

    @Test
    fun `quotes of the coming thirty days are not given away early`() = runBlocking {
        val ids = repository.homeFeed(today).toSet()
        for (i in 0L until 30L) assertTrue(repository.today(today.plusDays(i)).none { it.id in ids })
        assertTrue("but the rest of the pool is there", repository.byIds(ids.toList()).any { it.daily > 0 })
    }

    @Test
    fun `without a choice the feed uses the default topics`() = runBlocking {
        assertTrue(repository.homeFeed().size > 1000)
        prefs.topics = listOf("no-such-topic")
        assertTrue("an unknown topic is not a dead end", repository.homeFeed().size > 1000)
    }
}
