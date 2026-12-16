package com.example.motivational.qoutes.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.motivational.qoutes.R

/**
 * The web pages the menu and Settings open.
 *
 * The privacy policy is the page declared in Play Console (App content > Privacy policy). The
 * old Google Sites page asked for a sign-in, so users could not read it from the app. The old
 * developer page ("Elite Translator") no longer exists on Google Play.
 */
object AppLinks {
    const val PRIVACY_POLICY = "https://dailyquotes-f83a0.web.app/privacy"
    const val MORE_APPS = "https://play.google.com/store/apps/developer?id=NANO+SOLUTIONS"

    /** Opens [url] in a browser. A phone that has none gets a short message, not a crash. */
    fun open(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
        }
    }
}
