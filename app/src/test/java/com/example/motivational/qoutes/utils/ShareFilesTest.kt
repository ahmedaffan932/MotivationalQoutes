package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ShareFilesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun createsMissingSharedDirectory() {
        val shared = File(temp.root, "shared")
        prepareShareDirectory(shared)
        assertTrue(shared.isDirectory)
    }

    @Test
    fun removesOnlyOurOldJpegsDirectlyInsideShared() {
        val shared = temp.newFolder("shared")
        val now = 1_800_000_000_000L
        fun aged(name: String, age: Long) = File(shared, name).apply {
            writeText("keep")
            assertTrue(setLastModified(now - age))
        }
        val old = listOf("quote_1.jpg", "quote_2.jpg").map { aged(it, SHARED_KEEP_MILLIS + 60_000) }
        // A picture shared a moment ago may not have been opened by the other app yet.
        val recent = listOf(aged("quote_7.jpg", 5_000), aged("quote_8.jpg", SHARED_KEEP_MILLIS - 60_000))
        val keep = recent + listOf("other.jpg", "quote_3.png", "quote_4.jpg.bak").map {
            aged(it, SHARED_KEEP_MILLIS * 3)
        }
        val nested = temp.newFolder("shared", "quote_folder.jpg")
        val nestedImage = File(nested, "quote_5.jpg").apply { writeText("keep") }
        val sibling = temp.newFile("quote_6.jpg")

        prepareShareDirectory(shared, now)

        old.forEach { assertFalse(it.exists()) }
        (keep + nestedImage).forEach { assertEquals("keep", it.readText()) }
        assertTrue(sibling.isFile)
    }
}
