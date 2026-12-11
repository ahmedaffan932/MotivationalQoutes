package com.example.motivational.qoutes.share

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.motivational.qoutes.activities.FullViewActivity
import com.example.motivational.qoutes.activities.MainActivity
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.reader.FeedRequest
import com.example.motivational.qoutes.utils.Events
import kotlinx.coroutines.launch

/**
 * Where a shared link (https://host/q/code) comes in. Shows nothing itself: it passes the reader on to
 * the quote, or to the home screen when this version does not have that quote.
 *
 * It is a singleTask with the app's own affinity, so a link tapped in a chat opens in the app and not
 * inside the chat, and whatever the reader was doing in the app stays below it. Not excluded from
 * Recents: as the first screen of a task it would take the whole app out of there.
 */
class LinkActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        open(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    private fun open(link: Intent) {
        val alone = isTaskRoot
        val id = link.data?.let(ShareLinks::quoteIdFromLink)
        lifecycleScope.launch {
            val quote = id?.let { QuoteRepository.get(this@LinkActivity).byId(it) }
            Events.log(
                this@LinkActivity, Events.LINK_OPEN,
                "quote_id" to id?.let(QuoteIds::label),
                "channel" to link.data?.let(ShareLinks::channelOf),
                "found" to if (quote != null) 1 else 0,
            )
            val home = Intent(this@LinkActivity, MainActivity::class.java)
            val reader = quote?.let {
                FullViewActivity.intent(this@LinkActivity, FeedRequest(FeedRequest.Kind.SINGLE, quoteId = it.id))
            }
            val screens = listOfNotNull(home.takeIf { alone || reader == null }, reader)
            startActivities(screens.toTypedArray())
            finish()
        }
    }
}
