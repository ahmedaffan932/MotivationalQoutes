package com.example.motivational.qoutes.ui

import android.text.style.RelativeSizeSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.text.buildSpannedString
import androidx.core.text.inSpans
import androidx.core.text.italic
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.databinding.ItemQuotePageBinding
import com.example.motivational.qoutes.databinding.ItemSearchQuoteBinding

private fun TextView.showAuthor(quote: Quote) {
    isVisible = quote.author.isNotBlank()
    text = context.getString(R.string.author_line, quote.author)
}

/** Quote, author and book as one block, so they shrink together when the quote is long. */
private fun TextView.showQuote(quote: Quote) {
    text = buildSpannedString {
        append(quote.text)
        if (quote.author.isNotBlank()) {
            append("\n")
            inSpans(RelativeSizeSpan(0.35f)) { append("\n") }
            inSpans(RelativeSizeSpan(0.62f)) {
                append(context.getString(R.string.author_line, quote.author))
            }
            if (quote.work.isNotBlank()) {
                append("\n")
                inSpans(RelativeSizeSpan(0.5f)) { italic { append(quote.work) } }
            }
        }
    }
}

/** Full-screen pages in ReaderFragment. */
class QuotePageAdapter(
    quotes: List<Quote>,
    private val onTap: () -> Unit,
    private val onLongPress: (Quote) -> Unit,
) : RecyclerView.Adapter<QuotePageAdapter.Holder>() {

    class Holder(val binding: ItemQuotePageBinding) : RecyclerView.ViewHolder(binding.root)

    var quotes: List<Quote> = quotes
        private set

    /** [longer] starts with the quotes already here, so the page on screen stays where it is. */
    fun extend(longer: List<Quote>) {
        val before = quotes.size
        quotes = longer
        if (longer.size > before) notifyItemRangeInserted(before, longer.size - before)
    }

    override fun getItemCount() = quotes.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemQuotePageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val quote = quotes[position]
        with(holder.binding) {
            this.quote.showQuote(quote)
            root.setOnClickListener { onTap() }
            root.setOnLongClickListener { onLongPress(quote); true }
        }
    }
}

/** Rows in search results and collections. [onMore] adds a menu button to each row. */
class QuoteRowAdapter(
    private val onMore: ((Quote, View) -> Unit)? = null,
    private val onClick: (Quote) -> Unit,
) : RecyclerView.Adapter<QuoteRowAdapter.Holder>() {

    class Holder(val binding: ItemSearchQuoteBinding) : RecyclerView.ViewHolder(binding.root)

    var quotes: List<Quote> = emptyList()
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    override fun getItemCount() = quotes.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemSearchQuoteBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val quote = quotes[position]
        with(holder.binding) {
            this.quote.text = quote.text
            author.showAuthor(quote)
            root.setOnClickListener { onClick(quote) }
            more.isVisible = onMore != null
            more.setOnClickListener { onMore?.invoke(quote, it) }
        }
    }
}
