package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareTargetTest {
    @Test
    fun analyticsKeysAreUnique() {
        val keys = ShareTarget.values().map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun onlyMoreOpensTheChooser() {
        assertEquals(listOf(ShareTarget.MORE), ShareTarget.values().filter { it.packageName == null })
    }
}
