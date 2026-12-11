package com.example.motivational.qoutes.home

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.activities.FullViewActivity
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.databinding.ActivityCollectionBinding
import com.example.motivational.qoutes.reader.FeedRequest
import com.example.motivational.qoutes.share.ShareActivity
import com.example.motivational.qoutes.studio.StudioActivity
import com.example.motivational.qoutes.ui.QuoteRowAdapter
import com.example.motivational.qoutes.ui.drawBehindBars
import com.example.motivational.qoutes.ui.padForBars
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** The quotes in one collection, everything saved, or what someone wrote themself. */
class CollectionActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCollectionBinding
    private val repository by lazy { QuoteRepository.get(this) }
    private val id by lazy { intent.getLongExtra(EXTRA_ID, ALL) }
    private val isAll get() = id == ALL
    private val isOwn get() = id == OWN
    private val quotes = QuoteRowAdapter(onMore = ::showRowMenu, onClick = ::open)

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindBars()
        super.onCreate(savedInstanceState)
        binding = ActivityCollectionBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForBars(top = true)
        binding.quotes.padForBars(bottom = true)
        binding.quotes.adapter = quotes
        binding.btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.btnMore.isVisible = !isAll
        if (isOwn) {
            binding.btnMore.setImageResource(R.drawable.ic_add)
            binding.btnMore.contentDescription = getString(R.string.studio_title)
            binding.btnMore.setOnClickListener { startActivity(StudioActivity.intent(this)) }
        } else {
            binding.btnMore.setOnClickListener(::showCollectionMenu)
        }
        supportFragmentManager.setFragmentResultListener(CollectionSheet.RESULT, this) { _, _ -> load() }
    }

    override fun onStart() {
        super.onStart()
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            if (isAll) {
                binding.heading.setText(R.string.all_saved)
                show(repository.favourites())
                return@launch
            }
            if (isOwn) {
                binding.heading.setText(R.string.own_quotes)
                show(repository.ownQuotes())
                return@launch
            }
            val collection = repository.collection(id)
            if (collection == null) {
                finish()
                return@launch
            }
            binding.heading.text = collection.name
            show(repository.collectionQuotes(id))
        }
    }

    private fun show(list: List<Quote>) {
        quotes.quotes = list
        binding.empty.isVisible = list.isEmpty()
        binding.empty.setText(
            when {
                isAll -> R.string.no_favourites
                isOwn -> R.string.empty_own
                else -> R.string.empty_collection
            }
        )
    }

    private fun open(quote: Quote) {
        val request = when {
            isAll -> FeedRequest(FeedRequest.Kind.FAVOURITES, quoteId = quote.id)
            isOwn -> FeedRequest(FeedRequest.Kind.OWN, quoteId = quote.id)
            else -> FeedRequest(FeedRequest.Kind.COLLECTION, id.toString(), quote.id)
        }
        startActivity(FullViewActivity.intent(this, request, title = binding.heading.text.toString()))
    }

    private fun showRowMenu(quote: Quote, anchor: View) {
        menu(anchor).apply {
            menu.add(0, R.string.share, 0, R.string.share)
            menu.add(0, R.string.add_to_collection, 1, R.string.add_to_collection)
            if (quote.isOwn) menu.add(0, R.string.edit, 2, R.string.edit)
            if (isOwn) {
                menu.add(0, R.string.delete, 3, R.string.delete)
            } else {
                if (!isAll) menu.add(0, R.string.remove_from_collection, 3, R.string.remove_from_collection)
                menu.add(0, R.string.remove_favourite, 4, R.string.remove_favourite)
            }
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.string.share -> startActivity(
                        ShareActivity.intent(this@CollectionActivity, quote.id, "collection")
                    )
                    R.string.add_to_collection -> CollectionSheet.show(supportFragmentManager, quote)
                    R.string.remove_from_collection -> change { repository.file(quote, id, inside = false) }
                    R.string.remove_favourite -> removeFavourite(quote)
                    R.string.edit -> startActivity(StudioActivity.edit(this@CollectionActivity, quote.id))
                    R.string.delete -> deleteOwn(quote)
                }
                true
            }
            show()
        }
    }

    private fun removeFavourite(quote: Quote) = change {
        val removed = repository.removeFavourite(quote.id) ?: return@change
        Snackbar.make(binding.root, R.string.removed_favourite, Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) { change { repository.restore(removed) } }
            .show()
    }

    private fun deleteOwn(quote: Quote) = change {
        val deleted = repository.deleteOwn(quote.id) ?: return@change
        Snackbar.make(binding.root, R.string.own_deleted, Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) { change { repository.restoreOwn(deleted) } }
            .show()
    }

    private fun showCollectionMenu(anchor: View) {
        menu(anchor).apply {
            menu.add(0, R.string.rename, 0, R.string.rename)
            menu.add(0, R.string.delete, 1, R.string.delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.string.rename -> askCollectionName(
                        this@CollectionActivity, R.string.rename, binding.heading.text.toString()
                    ) { name -> change { repository.renameCollection(id, name) } }
                    R.string.delete -> confirmDelete()
                }
                true
            }
            show()
        }
    }

    private fun menu(anchor: View) = PopupMenu(ContextThemeWrapper(this, R.style.DarkMenu), anchor)

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.delete_collection_title, binding.heading.text))
            .setMessage(R.string.delete_collection_body)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    repository.deleteCollection(id)
                    finish()
                }
            }
            .show()
    }

    private fun change(block: suspend () -> Unit) {
        lifecycleScope.launch {
            block()
            load()
        }
    }

    companion object {
        private const val EXTRA_ID = "collection"
        private const val ALL = 0L
        private const val OWN = -1L

        fun intent(context: Context, id: Long): Intent =
            Intent(context, CollectionActivity::class.java).putExtra(EXTRA_ID, id)

        fun allSaved(context: Context): Intent = intent(context, ALL)

        fun own(context: Context): Intent = intent(context, OWN)
    }
}
