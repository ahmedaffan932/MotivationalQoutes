package com.example.motivational.qoutes.utils

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    @Test
    fun freshInstallShowsOnboardingUntilDone() {
        assertTrue(Onboarding.shouldShow(false, 100L, 100L))
        assertFalse(Onboarding.shouldShow(true, 100L, 100L))
    }

    @Test
    fun updateSkipsOnboardingEvenWithoutTheDoneFlag() {
        assertFalse(Onboarding.shouldShow(false, 100L, 200L))
    }

    @Test
    fun bothPageSetsEndWithTheOnlyReminderAndHavePictures() {
        for (seasonOn in listOf(true, false)) {
            val pages = Onboarding.pages(seasonOn)
            assertEquals(3, pages.size)
            assertEquals(listOf(false, false, true), pages.map { it.isReminder })
            assertTrue(pages.all { it.backgrounds.isNotEmpty() })
            assertTrue(pages[1].backgrounds.size > 1)
            assertArrayEquals(intArrayOf(UtilLists.wallpapers[1]), pages.last().backgrounds)
        }
    }

    @Test
    fun seasonalPagesStartWithTheFirstAndTenthSeasonalPictures() {
        val pages = Onboarding.pages(true)
        val seasonal = Season.backgrounds
        assertArrayEquals(intArrayOf(seasonal.first()), pages[0].backgrounds)
        assertEquals(seasonal.drop(9) + seasonal.take(9), pages[1].backgrounds.toList())
    }

    @Test
    fun ordinaryPagesUseOnlyOrdinaryPictures() {
        val pages = Onboarding.pages(false)
        assertTrue(pages.all { page -> page.backgrounds.none { it in Season.backgrounds } })
        assertArrayEquals(intArrayOf(UtilLists.wallpapers[0]), pages[0].backgrounds)
        assertEquals(UtilLists.wallpapers.take(8), pages[1].backgrounds.toList())
    }
}
