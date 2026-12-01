package com.example.motivational.qoutes.utils

import android.os.Build
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding

/**
 * Android 15+ draws apps that target API 35 or higher under the status and navigation bars.
 * These keep buttons and ads out from under the bars there. Older Android leaves room for the
 * bars itself, so nothing changes on it.
 */
object SystemBars {
    private val drawnUnderBars = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    private fun bars(insets: WindowInsetsCompat) = insets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
    )

    /** Adds the status bar's height to [view]'s top padding and the navigation bar's to its bottom. */
    fun padTopAndBottom(view: View) {
        if (!drawnUnderBars) return
        val top = view.paddingTop
        val bottom = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = bars(insets)
            v.updatePadding(top = top + bars.top, bottom = bottom + bars.bottom)
            insets
        }
    }

    /** Makes [spacer] exactly as tall as the navigation bar. */
    fun sizeToNavigationBar(spacer: View) {
        if (!drawnUnderBars) return
        ViewCompat.setOnApplyWindowInsetsListener(spacer) { v, insets ->
            val height = bars(insets).bottom
            if (v.layoutParams.height != height) v.updateLayoutParams { this.height = height }
            insets
        }
    }
}
