package com.example.motivational.qoutes.utils

import android.graphics.Color
import android.view.View
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updateLayoutParams

/** Padding on four sides, in pixels. */
data class Edges(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    companion object {
        fun of(view: View) = Edges(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom)
    }
}

/**
 * Every screen is drawn under the status and navigation bars, on every Android version.
 *
 * Android 15+ does that by itself for apps that target API 35 or higher. [edgeToEdge] does the
 * same on older Android, so all users get one layout (Play Console, Android vitals: "Edge-to-edge
 * may not display for all users"). The helpers below keep buttons, text and ads clear of the bars,
 * of a camera cutout (also at the side, in landscape) and, where asked, of the keyboard.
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

    /**
     * Hides the status bar. Unlike setting View.systemUiVisibility, this keeps the edge-to-edge
     * flags that [edgeToEdge] sets on Android 8 to 10.
     */
    fun hideStatusBar(window: Window) {
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.statusBars())
    }

    /**
     * The padding a view needs: its own [base] padding plus the [bars] (system bars and cutout) on
     * every side. With [keyboard], the bottom clears the on-screen keyboard ([imeBottom]) when that
     * is taller than the navigation bar.
     */
    fun padding(base: Edges, bars: Edges, imeBottom: Int, keyboard: Boolean): Edges {
        val bottom = if (keyboard) maxOf(bars.bottom, imeBottom) else bars.bottom
        return Edges(
            left = base.left + bars.left,
            top = base.top + bars.top,
            right = base.right + bars.right,
            bottom = base.bottom + bottom,
        )
    }

    private fun bars(insets: WindowInsetsCompat): Edges {
        val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        return Edges(i.left, i.top, i.right, i.bottom)
    }

    private fun View.setPadding(edges: Edges) = setPadding(edges.left, edges.top, edges.right, edges.bottom)

    /**
     * Pads [view] clear of the bars and the cutout on all four sides; with [keyboard], also clear of
     * the keyboard. [view] must receive the window insets. Each view in [alsoPad] gets the same bar
     * padding from those insets: for a view whose parent uses up the insets before they reach it
     * (the menu drawer's panel inside NavigationView). One listener per view: call this once.
     */
    fun padToBars(view: View, keyboard: Boolean = false, alsoPad: List<View> = emptyList()) {
        val base = Edges.of(view)
        val alsoBase = alsoPad.map { Edges.of(it) }
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = bars(insets)
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            v.setPadding(padding(base, bars, ime, keyboard))
            alsoPad.forEachIndexed { i, other -> other.setPadding(padding(alsoBase[i], bars, 0, false)) }
            insets
        }
    }

    /**
     * Makes [spacer] exactly as tall as the navigation bar, and pads [sides] left and right clear of
     * side bars and a cutout (landscape). One listener on [spacer]: call this once.
     */
    fun sizeToNavigationBar(spacer: View, sides: View) {
        val base = Edges.of(sides)
        ViewCompat.setOnApplyWindowInsetsListener(spacer) { v, insets ->
            val bars = bars(insets)
            if (v.layoutParams.height != bars.bottom) v.updateLayoutParams { this.height = bars.bottom }
            sides.setPadding(base.left + bars.left, base.top, base.right + bars.right, base.bottom)
            insets
        }
    }
}
