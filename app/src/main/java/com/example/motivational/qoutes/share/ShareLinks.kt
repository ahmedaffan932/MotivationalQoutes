package com.example.motivational.qoutes.share

import android.content.Context
import android.net.Uri
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerClient.InstallReferrerResponse
import com.android.installreferrer.api.InstallReferrerStateListener
import com.example.motivational.qoutes.BuildConfig
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.utils.Prefs
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.coroutines.resume

/** The link that travels with every shared card and brings a new reader back to the same quote. */
object ShareLinks {
    private const val STORE_ID = "com.quotes.motivation.quotesforyou.quotesandstatus"
    private const val CONTENT_PREFIX = "q_"
    private const val OLD_PRIVACY_PAGE = "https://sites.google.com/view/daily-positive-quotes/home"
    private val CHANNEL = Regex("[a-z_]{1,24}")

    fun storePage() = "https://play.google.com/store/apps/details?id=$STORE_ID"

    /**
     * Without a domain of our own the link goes to Google Play, which passes the quote to the app
     * after install. With one (gradle.properties: shareHost) it is https://host/q/code.
     */
    fun forQuote(quoteId: Long, channel: String, host: String = BuildConfig.SHARE_HOST): String {
        if (quoteId < 0) {
            // Someone's own words are on this phone only, so the link leads to the app, not to a quote.
            if (host.isNotBlank()) return "https://$host/?c=$channel"
            val referrer = "utm_source=share&utm_medium=$channel&utm_content=own"
            return storePage() + "&referrer=" + URLEncoder.encode(referrer, "UTF-8")
        }
        val code = QuoteIds.encode(quoteId)
        if (host.isNotBlank()) return "https://$host/q/$code?c=$channel"
        val referrer = "utm_source=share&utm_medium=$channel&utm_content=$CONTENT_PREFIX$code"
        return storePage() + "&referrer=" + URLEncoder.encode(referrer, "UTF-8")
    }

    /** The policy on our own site, or where it used to be until there is one. */
    fun privacyPage(host: String = BuildConfig.SHARE_HOST) =
        if (host.isNotBlank()) "https://$host/privacy" else OLD_PRIVACY_PAGE

    /** The quote in https://host/q/code. Anyone can send this address, so it is checked letter by letter. */
    fun quoteIdFromLink(link: Uri): Long? {
        val path = link.pathSegments
        if (link.scheme != "https" || path.size != 2 || path[0] != "q") return null
        return QuoteIds.decode(path[1])
    }

    /** Which app the link was sent through, when the address says so in the way [forQuote] writes it. */
    fun channelOf(link: Uri): String? =
        runCatching { link.getQueryParameter("c") }.getOrNull()?.takeIf { CHANNEL.matches(it) }

    /** The quote in an install referrer, or null when the install did not come from a shared card. */
    fun quoteIdFromReferrer(referrer: String): Long? {
        val values = referrer.split('&').mapNotNull { pair ->
            val (key, value) = pair.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            key to runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault("")
        }.toMap()
        if (values["utm_source"] != "share") return null
        val content = values["utm_content"].orEmpty()
        if (!content.startsWith(CONTENT_PREFIX)) return null
        return QuoteIds.decode(content.removePrefix(CONTENT_PREFIX))
    }
}

/** Asks Google Play, once per install, whether a shared card led here. */
object ShareInstall {
    private const val TIMEOUT_MS = 4000L

    suspend fun sharedQuoteId(context: Context): Long? {
        val prefs = Prefs.get(context)
        if (prefs.referrerHandled) return null
        val answer = withTimeoutOrNull(TIMEOUT_MS) { ask(context.applicationContext) } ?: return null
        prefs.referrerHandled = true
        return ShareLinks.quoteIdFromReferrer(answer)
    }

    /** Null means try again next time; an empty answer means there is nothing to know. */
    private suspend fun ask(context: Context): String? = suspendCancellableCoroutine { waiting ->
        val client = InstallReferrerClient.newBuilder(context).build()
        fun finish(answer: String?) {
            if (waiting.isActive) waiting.resume(answer)
        }
        waiting.invokeOnCancellation { runCatching { client.endConnection() } }
        try {
            client.startConnection(object : InstallReferrerStateListener {
                override fun onInstallReferrerSetupFinished(code: Int) {
                    val answer = when (code) {
                        InstallReferrerResponse.OK ->
                            runCatching { client.installReferrer.installReferrer.orEmpty() }.getOrNull()
                        InstallReferrerResponse.FEATURE_NOT_SUPPORTED,
                        InstallReferrerResponse.PERMISSION_ERROR,
                        InstallReferrerResponse.DEVELOPER_ERROR -> ""
                        else -> null
                    }
                    runCatching { client.endConnection() }
                    finish(answer)
                }

                override fun onInstallReferrerServiceDisconnected() = finish(null)
            })
        } catch (e: RuntimeException) {
            // Phones without Google Play throw here instead of answering.
            finish("")
        }
    }
}
