package com.example.motivational.qoutes.utils

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.ktx.Firebase
import java.time.LocalDate

object ReviewPrompt {
    @Volatile
    private var askOnReturn = false

    fun shouldAsk(shares: Int, askedIn: String?, period: String): Boolean =
        shares >= 2 && askedIn != period

    fun period(today: LocalDate): String = if (Season.isOn(today)) "ny2027" else "always"

    fun recordShare(context: Context) {
        UtilSharedPerefs.setShareCount(context, UtilSharedPerefs.getShareCount(context) + 1)
        askOnReturn = true
    }

    fun onReturn(activity: Activity) {
        if (!askOnReturn) return
        askOnReturn = false

        val currentPeriod = period(LocalDate.now())
        val shares = UtilSharedPerefs.getShareCount(activity)
        val askedIn = UtilSharedPerefs.getReviewAskedIn(activity, currentPeriod)
        if (!shouldAsk(shares, askedIn, currentPeriod)) return

        UtilSharedPerefs.setReviewAskedIn(activity, currentPeriod)
        Firebase.analytics.logEvent("review_prompt", null)
        val manager = ReviewManagerFactory.create(activity)
        manager.requestReviewFlow().addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                Log.w("ReviewPrompt", "Review request failed", task.exception)
            } else if (!activity.isFinishing && !activity.isDestroyed) {
                manager.launchReviewFlow(activity, task.result)
            }
        }
    }
}
