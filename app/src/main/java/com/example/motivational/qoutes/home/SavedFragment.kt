package com.example.motivational.qoutes.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.CollectionSummary
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.databinding.FragmentSavedBinding
import com.example.motivational.qoutes.databinding.ItemCollectionBinding
import com.example.motivational.qoutes.databinding.ItemSavedNoteBinding
import com.example.motivational.qoutes.reader.ReaderFragment
import com.example.motivational.qoutes.ui.Backdrops
import com.example.motivational.qoutes.ui.padForBars
import kotlinx.coroutines.launch

/** Everything saved, and the collections it is sorted into. */
class SavedFragment : Fragment() {
    private val adapter = SavedAdapter(
        onAll = { startActivity(CollectionActivity.allSaved(requireContext())) },
        onOwn = { startActivity(CollectionActivity.own(requireContext())) },
        onCollection = { startActivity(CollectionActivity.intent(requireContext(), it.id)) },
        onNew = ::createCollection,
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = FragmentSavedBinding.inflate(inflater, container, false)
        binding.toolbar.padForBars(top = true)
        binding.btnMenu.setOnClickListener { (activity as? ReaderFragment.Host)?.openMenu() }
        binding.savedList.adapter = adapter
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        load()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        if (!hidden) load()
    }

    private fun load() {
        viewLifecycleOwner.lifecycleScope.launch {
            val repository = QuoteRepository.get(requireContext())
            adapter.show(repository.favouriteIds().size, repository.ownQuoteCount(), repository.collections())
        }
    }

    private fun createCollection() = askCollectionName(requireContext()) { name ->
        viewLifecycleOwner.lifecycleScope.launch {
            QuoteRepository.get(requireContext()).createCollection(name)
            load()
        }
    }
}

private class SavedAdapter(
    private val onAll: () -> Unit,
    private val onOwn: () -> Unit,
    private val onCollection: (CollectionSummary) -> Unit,
    private val onNew: () -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private class RowHolder(val row: ItemCollectionBinding) : RecyclerView.ViewHolder(row.root)
    private class NoteHolder(note: ItemSavedNoteBinding) : RecyclerView.ViewHolder(note.root)

    private var saved = 0
    private var own = 0
    private var collections: List<CollectionSummary> = emptyList()

    fun show(saved: Int, own: Int, collections: List<CollectionSummary>) {
        this.saved = saved
        this.own = own
        this.collections = collections
        notifyDataSetChanged()
    }

    // All saved, my own, the collections, "new collection", and the note about backups.
    override fun getItemCount() = collections.size + 4

    override fun getItemViewType(position: Int) = if (position == itemCount - 1) NOTE else ROW

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == NOTE) NoteHolder(ItemSavedNoteBinding.inflate(inflater, parent, false))
        else RowHolder(ItemCollectionBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder !is RowHolder) return
        val collection = collections.getOrNull(position - 2)
        with(holder.row) {
            val resources = root.resources
            when {
                collection != null -> {
                    cover.setImageResource(Backdrops.at(collection.id.toInt()))
                    mark.setImageDrawable(null)
                    name.text = collection.name
                    count.text = resources.getQuantityString(R.plurals.quote_count, collection.size, collection.size)
                    root.setOnClickListener { onCollection(collection) }
                }

                position == 0 -> {
                    cover.setImageResource(R.color.surface)
                    mark.setImageResource(R.drawable.ic_heart)
                    mark.setColorFilter(root.context.getColor(R.color.clr_dark_orange))
                    name.setText(R.string.all_saved)
                    count.text = resources.getQuantityString(R.plurals.quote_count, saved, saved)
                    root.setOnClickListener { onAll() }
                }

                position == 1 -> {
                    cover.setImageResource(R.color.surface)
                    mark.setImageResource(R.drawable.ic_edit)
                    mark.setColorFilter(root.context.getColor(R.color.clr_dark_orange))
                    name.setText(R.string.own_quotes)
                    count.text = resources.getQuantityString(R.plurals.quote_count, own, own)
                    root.setOnClickListener { onOwn() }
                }

                else -> {
                    cover.setImageResource(R.color.surface)
                    mark.setImageResource(R.drawable.ic_add)
                    mark.setColorFilter(root.context.getColor(R.color.white))
                    name.setText(R.string.new_collection)
                    root.setOnClickListener { onNew() }
                }
            }
            count.isVisible = collection != null || position < 2
        }
    }

    private companion object {
        const val ROW = 0
        const val NOTE = 1
    }
}
