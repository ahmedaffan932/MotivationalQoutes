package com.example.motivational.qoutes.ui

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.util.DisplayMetrics
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

/** Draw behind the system bars, with light icons because every screen is dark. Call before setContentView. */
fun ComponentActivity.drawBehindBars() {
    val bars = SystemBarStyle.dark(Color.TRANSPARENT)
    enableEdgeToEdge(bars, bars)
}

/** Adds the system bars, camera cutout and (optionally) keyboard to this view's own padding. */
fun View.padForBars(top: Boolean = false, bottom: Boolean = false, keyboard: Boolean = false) {
    val left = paddingLeft
    val originalTop = paddingTop
    val right = paddingRight
    val originalBottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val ime = if (keyboard) insets.getInsets(WindowInsetsCompat.Type.ime()).bottom else 0
        view.updatePadding(
            left = left + bars.left,
            top = originalTop + if (top) bars.top else 0,
            right = right + bars.right,
            bottom = originalBottom + if (bottom) maxOf(bars.bottom, ime) else 0,
        )
        insets
    }
}

/** Opens the whole sheet at once; half of one hides its button in landscape. Call from onStart. */
fun BottomSheetDialogFragment.openFully() {
    (dialog as? BottomSheetDialog)?.behavior?.apply {
        skipCollapsed = true
        state = BottomSheetBehavior.STATE_EXPANDED
    }
}

/** The whole screen in pixels, width and height, behind the bars too. */
fun Activity.screenSize(): Pair<Int, Int> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = windowManager.maximumWindowMetrics.bounds
        return bounds.width() to bounds.height()
    }
    val metrics = DisplayMetrics()
    @Suppress("DEPRECATION")
    windowManager.defaultDisplay.getRealMetrics(metrics)
    return metrics.widthPixels to metrics.heightPixels
}
