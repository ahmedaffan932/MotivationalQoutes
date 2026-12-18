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
    fun removesOnlyOurJpegsDirectlyInsideShared() {
        val shared = temp.newFolder("shared")
        val old = listOf("quote_1.jpg", "quote_2.jpg").map {
            File(shared, it).apply { writeText("old") }
        }
        val keep = listOf("other.jpg", "quote_3.png", "quote_4.jpg.bak").map {
            File(shared, it).apply { writeText("keep") }
        }
        val nested = temp.newFolder("shared", "quote_folder.jpg")
        val nestedImage = File(nested, "quote_5.jpg").apply { writeText("keep") }
        val sibling = temp.newFile("quote_6.jpg")

        prepareShareDirectory(shared)

        old.forEach { assertFalse(it.exists()) }
        (keep + nestedImage).forEach { assertEquals("keep", it.readText()) }
        assertTrue(sibling.isFile)
    }
}
