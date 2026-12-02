package com.example.motivational.qoutes.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A category opens once per tap: a double tap never opens a second screen or one over an ad. */
class TapGuardTest {

    @Test
    fun onlyTheFirstTapGoesThrough() {
        val guard = TapGuard()
        assertTrue(guard.tryEnter())
        assertFalse(guard.tryEnter())
        assertFalse(guard.tryEnter())
    }

    @Test
    fun theNextTapGoesThroughAfterReset() {
        val guard = TapGuard()
        assertTrue(guard.tryEnter())
        guard.reset()
        assertTrue(guard.tryEnter())
        assertFalse(guard.tryEnter())
    }

    @Test
    fun resetBeforeAnyTapIsHarmless() {
        val guard = TapGuard()
        guard.reset()
        assertTrue(guard.tryEnter())
    }
}
