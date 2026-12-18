package com.example.motivational.qoutes.database

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class QuoteImportDbTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: QuotDao
    private val wish = SeedItem(-1, "A good year to you.", "", listOf("classic"), 300.0, SEASON_CATEGORY, 2)
    private val seed = SeedFile(1, listOf(wish, wish.copy(id = -2), wish.copy(id = -3)))
    private val mainRow = """{"Author":"","Category":"life","Popularity":2,"Quote":"Today","Tags":[]}"""

    @Before
    fun openDatabase() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.userDao()
    }

    @After
    fun closeDatabase() {
        db.close()
    }

    @Test
    fun repeatedSeedWithOrWithoutVersionHintGivesNoDuplicates() = runTest {
        QuoteImport.applySeed(db, 0, seed)
        QuoteImport.applySeed(db, 0, seed)
        QuoteImport.applySeed(db, 1, seed)
        assertEquals(listOf(-3, -2, -1), dao.seasonIds().sorted())
    }

    @Test
    fun invalidReplacementLeavesCommittedSeedIntact() = runTest {
        QuoteImport.applySeed(db, 0, seed)
        val invalid = SeedFile(2, listOf(wish.copy(Quote = "")))
        assertFalse(QuoteImport.applySeed(db, 1, invalid))
        assertEquals(listOf(-3, -2, -1), dao.seasonIds().sorted())
        assertEquals(3, dao.readByCat(SEASON_CATEGORY).count { it.Quote == wish.Quote })
    }

    @Test
    fun refreshUpdatesTextFieldsAndPreservesFavouriteAndWallpaper() = runTest {
        QuoteImport.applySeed(db, 0, seed)
        dao.updateQoute(wish.toRow().copy(isFav = 1, wall = 12))
        val revised = wish.copy(Quote = "A bright year.", Author = "A friend",
            Tags = listOf("friends"), Popularity = 123.0, wall = 4)
        QuoteImport.applySeed(db, 1, SeedFile(2, listOf(revised)))
        assertEquals(revised.toRow().copy(isFav = 1, wall = 12), dao.readAllFav().single())
    }

    @Test
    fun droppedRowsAreRemovedUnlessFavourite() = runTest {
        QuoteImport.applySeed(db, 0, seed)
        dao.updateQoute(wish.toRow().copy(id = -2, isFav = 1))
        QuoteImport.applySeed(db, 1, SeedFile(2, listOf(wish)))
        assertEquals(listOf(-2, -1), dao.seasonIds().sorted())
        assertEquals(-2, dao.readAllFav().single().id)
    }

    @Test
    fun countAndRandomSelectionExcludeSeasonRows() = runTest {
        QuoteImport.applySeed(db, 0, seed)
        assertEquals(0, dao.countMain(SEASON_CATEGORY))
        assertNull(dao.getRandomObject())
        QuoteImport.importMain(db, "[$mainRow]".byteInputStream())
        assertEquals(1, dao.countMain(SEASON_CATEGORY))
        assertTrue(requireNotNull(dao.getRandomObject()).id > 0)
    }

    @Test
    fun secondImportAfterAnotherOneFinishedAddsNothing() = runTest {
        QuoteImport.importMain(db, "[$mainRow,$mainRow]".byteInputStream())
        QuoteImport.importMain(db, "[$mainRow,$mainRow]".byteInputStream())
        assertEquals(2, dao.countMain(SEASON_CATEGORY))
    }

    @Test
    fun brokenMainStreamRollsBackCompletedBatchesAndKeepsSeed() = runTest {
        val broken = List(501) { mainRow }.joinToString(prefix = "[", postfix = "")
        QuoteImport.applySeed(db, 0, seed)
        val failure = runCatching { QuoteImport.importMain(db, broken.byteInputStream()) }.exceptionOrNull()
        assertTrue("Expected a truncated stream, got $failure", failure is IOException)
        assertEquals(0, dao.countMain(SEASON_CATEGORY))
        assertEquals(3, dao.seasonIds().size)
        QuoteImport.importMain(db, "[$mainRow]".byteInputStream())
        assertEquals(1, dao.countMain(SEASON_CATEGORY))
    }
}
