package com.example.motivational.qoutes.utils

object ShareText {
    fun link(packageName: String, campaign: String): String =
        "https://play.google.com/store/apps/details?id=$packageName" +
            "&referrer=utm_source%3Dshare%26utm_medium%3Dapp%26utm_campaign%3D$campaign"

    fun campaign(seasonal: Boolean) = if (seasonal) "ny2027" else "quote"
}
