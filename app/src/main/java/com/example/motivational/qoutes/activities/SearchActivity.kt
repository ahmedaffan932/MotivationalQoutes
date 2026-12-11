package com.example.motivational.qoutes.activities

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.data.Topics
import com.example.motivational.qoutes.databinding.ActivitySearchBinding
import com.example.motivational.qoutes.reader.FeedRequest
import com.example.motivational.qoutes.ui.QuoteRowAdapter
import com.example.motivational.qoutes.ui.drawBehindBars
import com.example.motivational.qoutes.ui.padForBars
import com.example.motivational.qoutes.utils.Events
import com.google.android.material.chip.Chip
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Searches the words, the author, the book and the topic of every quote. */
class SearchActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySearchBinding
    private var search: Job? = null
    private val results = QuoteRowAdapter { quote ->
        startActivity(
            FullViewActivity.intent(
                this, FeedRequest(FeedRequest.Kind.SEARCH, query(), quote.id)
            )
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindBars()
        super.onCreate(savedInstanceState)
        binding = ActivitySearchBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForBars(top = true)
        binding.results.padForBars(bottom = true, keyboard = true)
        binding.results.adapter = results

        binding.btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.btnClear.setOnClickListener { binding.input.text?.clear() }
        binding.input.doAfterTextChanged { refresh() }
        binding.input.setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_SEARCH).also { if (it) hideKeyboard() }
        }
        refresh()
        if (savedInstanceState == null) binding.input.requestFocus()
    }

    private fun query() = binding.input.text?.toString().orEmpty().trim()

    private fun refresh() {
        val query = query()
        binding.btnClear.isInvisible = query.isEmpty()
        showTopics(query)
        search?.cancel()
        if (query.isEmpty()) {
            results.quotes = emptyList()
            binding.empty.isVisible = false
            return
        }
        search = lifecycleScope.launch {
            delay(TYPING_PAUSE_MS)
            val found = QuoteRepository.get(this@SearchActivity).search(query)
            results.quotes = found
            binding.results.scrollToPosition(0)
            binding.empty.isVisible = found.isEmpty()
            binding.empty.text = getString(R.string.no_results, query)
            // What was typed stays on the phone; only whether it worked is counted.
            Events.log(this@SearchActivity, Events.SEARCH, "results" to found.size)
        }
    }

    private fun showTopics(query: String) {
        binding.topics.removeAllViews()
        Topics.all.filter { getString(it.title).contains(query, ignoreCase = true) }.forEach { topic ->
            binding.topics.addView(Chip(this).apply {
                setText(topic.title)
                setOnClickListener {
                    startActivity(
                        FullViewActivity.intent(
                            this@SearchActivity, FeedRequest(FeedRequest.Kind.TOPIC, topic.slug)
                        )
                    )
                }
            })
        }
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(binding.input.windowToken, 0)
    }

    private companion object {
        const val TYPING_PAUSE_MS = 200L
    }
}
