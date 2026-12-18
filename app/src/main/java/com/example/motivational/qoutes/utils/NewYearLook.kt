package com.example.motivational.qoutes.utils

import java.time.LocalDate

object NewYearLook {
    private val start = LocalDate.of(2026, 12, 20)
    private val end = LocalDate.of(2027, 1, 10)

    fun isOn(today: LocalDate, remote: String): Boolean =
        today in start..end && remote.trim().lowercase() != "off"
}
