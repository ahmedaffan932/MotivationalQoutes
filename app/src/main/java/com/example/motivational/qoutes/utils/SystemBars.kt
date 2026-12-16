package com.example.motivational.qoutes.utils

import android.graphics.Color
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding

/**
 * Every screen is drawn under the status and navigation bars, on every Android version.
 *
 * Android 15+ does that by itself for apps that target API 35 or higher. [edgeToEdge] does the
 * same on older Android, so all users get one layout (Play Console, Android vitals: "Edge-to-edge
 * may not display for all users"). The other two keep buttons and ads out from under the bars.
 */
object SystemBars {

    /**
     * Transparent bars with light icons, for the app's dark screens. Call in onCreate, before
     * setContentView.
     */
    fun edgeToEdge(activity: ComponentActivity) {
        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
    }

    private fun bars(insets: WindowInsetsCompat) = insets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
    )

    /** Adds the status bar's height to [view]'s top padding and the navigation bar's to its bottom. */
    fun padTopAndBottom(view: View) {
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
        ViewCompat.setOnApplyWindowInsetsListener(spacer) { v, insets ->
            val height = bars(insets).bottom
            if (v.layoutParams.height != height) v.updateLayoutParams { this.height = height }
            insets
        }
    }
}
