package com.example.motivational.qoutes.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NewYearLookTest {
    @Test
    fun includesBothEndsOfTheSeasonalLook() {
        assertFalse(NewYearLook.isOn(LocalDate.of(2026, 12, 19), "on"))
        assertTrue(NewYearLook.isOn(LocalDate.of(2026, 12, 20), "on"))
        assertTrue(NewYearLook.isOn(LocalDate.of(2027, 1, 10), "on"))
        assertFalse(NewYearLook.isOn(LocalDate.of(2027, 1, 11), "on"))
    }

    @Test
    fun onlyOffDisablesTheLookDuringTheWindow() {
        val today = LocalDate.of(2027, 1, 1)
        assertFalse(NewYearLook.isOn(today, "OFF "))
        assertTrue(NewYearLook.isOn(today, ""))
    }
}
