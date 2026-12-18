package com.example.motivational.qoutes.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

class QuoteStreamTest {
    private fun array(size: Int) = (1..size).joinToString(prefix = "[", postfix = "]") {
        """{"Author":"","Category":"life","Popularity":1.0,"Quote":"Quote $it","Tags":["life"]}"""
    }

    @Test
    fun preservesOrderAndGsonDefaultsAcrossBatches() {
        val batches = quoteBatches(array(1001).byteInputStream()).toList()
        assertEquals(listOf(500, 500, 1), batches.map { it.size })
        val rows = batches.flatten()
        assertEquals((1..1001).map { "Quote $it" }, rows.map { it.Quote })
        assertTrue(rows.all { it.id == 0 && it.isFav == 0 && it.wall == 0 })
    }

    @Test
    fun exactMultipleHasNoEmptyFinalBatch() {
        assertEquals(listOf(500), quoteBatches(array(500).byteInputStream()).map { it.size }.toList())
    }

    @Test
    fun emptyArrayProducesNoBatches() {
        assertTrue(quoteBatches("[]".byteInputStream()).none())
    }

    /** The real archive, read the way the app reads it on first launch. */
    @Test
    fun bundledArchiveStreamsEveryQuote() {
        ZipInputStream(File("src/main/assets/archive.zip").inputStream().buffered()).use { zip ->
            openQuotesEntry(zip)
            val rows = quoteBatches(zip).flatten().toList()
            assertEquals(48046, rows.size)
            assertTrue(rows.all { it.id == 0 })
            assertTrue(rows.none { it.Category == SEASON_CATEGORY })
            // Gson can leave a field null that Kotlin calls non-null; Room would then refuse the import.
            assertTrue(rows.all { present(it.Quote) && present(it.Author) && present(it.Category) && present(it.Tags) })
        }
    }

    private fun present(value: Any?) = value != null

    @Test
    fun truncatedArrayThrowsAfterACompleteBatch() {
        val batches = quoteBatches(array(501).dropLast(1).byteInputStream()).iterator()
        assertEquals(500, batches.next().size)
        assertThrows(IOException::class.java) { batches.hasNext() }
    }
}
