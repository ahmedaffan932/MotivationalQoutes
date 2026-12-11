package com.example.motivational.qoutes.ui

import androidx.annotation.DrawableRes
import com.example.motivational.qoutes.R

/** The photos behind quotes while reading. */
object Backdrops {
    private val all = intArrayOf(
        R.drawable.rp8, R.drawable.rp1, R.drawable.rp2, R.drawable.rp3, R.drawable.rp4,
        R.drawable.rp5, R.drawable.rp36, R.drawable.rp6, R.drawable.rp7, R.drawable.rp35,
        R.drawable.rp9, R.drawable.rp10, R.drawable.rp11, R.drawable.rp12, R.drawable.rp13,
        R.drawable.rp14, R.drawable.rp15, R.drawable.rp16, R.drawable.rp17, R.drawable.rp39,
        R.drawable.rp18, R.drawable.rp19, R.drawable.rp20, R.drawable.rp21, R.drawable.rp22,
        R.drawable.rp23, R.drawable.rp37, R.drawable.rp24, R.drawable.rp25, R.drawable.rp26,
        R.drawable.rp27, R.drawable.rp28, R.drawable.rp29, R.drawable.rp30, R.drawable.rp31,
        R.drawable.rp38, R.drawable.rp32, R.drawable.rp34,
    )

    @DrawableRes
    fun at(index: Int): Int = all[Math.floorMod(index, all.size)]

    /** Always the same photo for the same quote. */
    fun indexFor(quoteId: Long): Int = Math.floorMod(quoteId, all.size.toLong()).toInt()
}
