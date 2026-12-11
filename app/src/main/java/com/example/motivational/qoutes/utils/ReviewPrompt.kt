package com.example.motivational.qoutes.utils

import android.app.Activity
import android.util.Log
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Asks Google Play for its own rating dialog once someone clearly likes the app. Everyone gets the
 * same dialog: Play does not allow asking "do you like it?" first. Play decides whether to show it.
 */
object ReviewPrompt {
    private const val SHARES = 3
    private const val STREAK = 5
    private val PAUSE = TimeUnit.DAYS.toMillis(120)

    fun isDue(shares: Int, streak: Int, lastAsked: Long, now: Long): Boolean =
        (shares >= SHARES || streak >= STREAK) && (lastAsked == 0L || now - lastAsked >= PAUSE)

    suspend fun ask(activity: Activity) {
        val manager = ReviewManagerFactory.create(activity)
        try {
            val review = manager.requestReview()
            Prefs.get(activity).reviewAskedAt = System.currentTimeMillis()
            Events.log(activity, Events.REVIEW_ASKED)
            manager.launchReview(activity, review)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No Google Play on this phone, no network, or Play had a problem. Never worth a crash.
            Log.w("ReviewPrompt", "Google Play could not show a rating dialog", e)
        }
    }
}
