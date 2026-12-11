package com.example.motivational.qoutes.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

object Clipboard {
    fun copy(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Quote", text))
    }
}
