package com.example.motivational.qoutes.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.commit
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.reader.FeedRequest
import com.example.motivational.qoutes.reader.ReaderFragment
import com.example.motivational.qoutes.ui.drawBehindBars
import com.example.motivational.qoutes.utils.Events

/** The reader as a screen of its own: a topic, a search result, saved quotes or one quote from outside. */
class FullViewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindBars()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_full_view)
        if (savedInstanceState != null) return
        val request = intent.toRequest()
        supportFragmentManager.commit {
            replace(R.id.reader, ReaderFragment.of(request, intent.getStringExtra(EXTRA_TITLE)))
        }
        logEntry(request)
    }

    private fun logEntry(request: FeedRequest) {
        val event = when (intent.getStringExtra(EXTRA_SOURCE)) {
            SOURCE_NOTIFICATION -> Events.NOTIFICATION_OPEN
            SOURCE_INSTALL -> Events.INSTALL_FROM_SHARE
            SOURCE_WIDGET -> Events.WIDGET_OPEN
            else -> null
        }
        if (event != null) Events.log(this, event, "quote_id" to QuoteIds.label(request.quoteId))
        when (request.kind) {
            FeedRequest.Kind.TOPIC -> Events.log(this, Events.TOPIC_OPEN, "topic" to request.arg)
            FeedRequest.Kind.WEEK -> Events.log(this, Events.WEEK_OPEN)
            else -> Unit
        }
    }

    companion object {
        const val SOURCE_NOTIFICATION = "notification"
        const val SOURCE_INSTALL = "install"
        const val SOURCE_WIDGET = "widget"

        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ARG = "arg"
        private const val EXTRA_QUOTE_ID = "quote_id"
        private const val EXTRA_SOURCE = "source"
        private const val EXTRA_TITLE = "title"

        fun intent(
            context: Context, request: FeedRequest, source: String? = null, title: String? = null
        ): Intent = Intent(context, FullViewActivity::class.java)
            .putExtra(EXTRA_KIND, request.kind.name)
            .putExtra(EXTRA_ARG, request.arg)
            .putExtra(EXTRA_QUOTE_ID, request.quoteId)
            .putExtra(EXTRA_SOURCE, source)
            .putExtra(EXTRA_TITLE, title)

        private fun Intent.toRequest() = FeedRequest(
            kind = FeedRequest.Kind.entries.firstOrNull { it.name == getStringExtra(EXTRA_KIND) }
                ?: FeedRequest.Kind.TODAY,
            arg = getStringExtra(EXTRA_ARG).orEmpty(),
            quoteId = getLongExtra(EXTRA_QUOTE_ID, 0L),
        )
    }
}
