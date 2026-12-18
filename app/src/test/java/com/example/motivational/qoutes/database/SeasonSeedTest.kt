package com.example.motivational.qoutes.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SeasonSeedTest {
    private val item = SeedItem(-1, "Welcome January.", "", listOf("classic"), 300.0, "new year", 0)
    private val second = item.copy(id = -2, Tags = listOf("friends"), wall = 15)
    private val seed = SeedFile(2, listOf(item, second))

    @Test
    fun parsesAssetFieldNamesAndAllowsEmptyAuthor() {
        val json = """{"version":2,"items":[{"id":-1,"Quote":"Welcome January.","Author":"",
            "Tags":["classic"],"Popularity":300.0,"Category":"new year","wall":0}]}"""
        assertEquals(SeedFile(2, listOf(item)), SeasonSeed.parse(json))
        assertTrue(SeasonSeed.validate(seed).isEmpty())
    }

    @Test
    fun checksEveryRowRuleAndBoundary() {
        val invalid = listOf(
            item.copy(id = 0), item.copy(id = 1), item.copy(Category = "New Year"),
            item.copy(Quote = null), item.copy(Quote = "  "), item.copy(Quote = "x".repeat(221)),
            item.copy(Tags = null), item.copy(Tags = emptyList()), item.copy(Tags = listOf("work")),
            item.copy(Tags = listOf("love", "family")), item.copy(wall = -1),
            item.copy(wall = BACKGROUND_COUNT), item.copy(Author = null)
        )
        for (row in invalid) {
            assertFalse(row.toString(), SeasonSeed.validate(SeedFile(1, listOf(row))).isEmpty())
        }
        val edge = item.copy(Quote = "x".repeat(220), wall = BACKGROUND_COUNT - 1)
        assertTrue(SeasonSeed.validate(SeedFile(1, listOf(edge))).isEmpty())
    }

    @Test
    fun rejectsEmptySeedAndDuplicateIds() {
        assertFalse(SeasonSeed.validate(SeedFile(1, emptyList())).isEmpty())
        assertFalse(SeasonSeed.validate(SeedFile(1, listOf(item, second.copy(id = item.id)))).isEmpty())
    }

    @Test
    fun freshInstallInsertsEveryRow() {
        assertEquals(SeedPlan(seed.items, true), SeasonSeed.plan(emptySet(), 0, seed))
    }

    @Test
    fun olderVersionInsertsOnlyMissingRowsAndRefreshesTexts() {
        assertEquals(SeedPlan(listOf(second), true), SeasonSeed.plan(setOf(item.id), 1, seed))
    }

    @Test
    fun sameVersionTwiceFillsGapsThenDoesNothing() {
        val first = SeasonSeed.plan(setOf(item.id), 2, seed)
        assertEquals(SeedPlan(listOf(second), false), first)
        val ids = setOf(item.id) + first.toInsert.map { it.id }
        assertEquals(SeedPlan(emptyList(), false), SeasonSeed.plan(ids, 2, seed))
    }

    @Test
    fun bundledAssetIsValidAndCoversEveryGroup() {
        val seedFile = SeasonSeed.parse(File("src/main/assets/newyear_2027.json").readText())
        assertEquals(emptyList<String>(), SeasonSeed.validate(seedFile))
        assertEquals(GROUPS.toSet(), seedFile.items.flatMap { requireNotNull(it.Tags) }.toSet())
    }
}
