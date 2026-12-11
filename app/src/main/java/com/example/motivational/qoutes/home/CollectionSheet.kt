package com.example.motivational.qoutes.home

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.os.BundleCompat
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.CollectionSummary
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.databinding.DialogCollectionNameBinding
import com.example.motivational.qoutes.databinding.ItemCollectionChoiceBinding
import com.example.motivational.qoutes.databinding.SheetCollectionsBinding
import com.example.motivational.qoutes.ui.openFully
import com.example.motivational.qoutes.ui.padForBars
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

/** Asks for a name; the button works only once there is one. */
internal fun askCollectionName(
    context: Context,
    @StringRes button: Int = R.string.collection_create,
    current: String = "",
    onName: (String) -> Unit,
) {
    val builder = AlertDialog.Builder(context)
    // The builder's context has the dialog's colours; the screen's own would give dark text on dark.
    val view = DialogCollectionNameBinding.inflate(LayoutInflater.from(builder.context))
    view.name.setText(current)
    view.name.setSelection(view.name.length())
    val dialog = builder
        .setTitle(if (current.isEmpty()) R.string.new_collection else R.string.rename)
        .setView(view.root)
        .setNegativeButton(R.string.cancel, null)
        .setPositiveButton(button) { _, _ -> onName(view.name.text.toString().trim()) }
        .create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    dialog.show()
    val ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
    ok.isEnabled = current.isNotBlank()
    view.name.doAfterTextChanged { ok.isEnabled = !it.isNullOrBlank() }
    view.name.requestFocus()
}

/** Which collections one quote belongs to. */
class CollectionSheet : BottomSheetDialogFragment() {
    private val repository by lazy { QuoteRepository.get(requireContext()) }
    private val quote by lazy {
        checkNotNull(BundleCompat.getParcelable(requireArguments(), ARG_QUOTE, Quote::class.java))
    }
    private val adapter = ChoiceAdapter { collection, inside -> change { repository.file(quote, collection.id, inside) } }

    override fun getTheme() = R.style.SheetTheme

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = SheetCollectionsBinding.inflate(inflater, container, false)
        binding.root.padForBars(bottom = true)
        binding.list.adapter = adapter
        binding.btnNew.setOnClickListener {
            askCollectionName(requireContext()) { name ->
                change { repository.file(quote, repository.createCollection(name), inside = true) }
            }
        }
        binding.btnDone.setOnClickListener { dismiss() }
        load()
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        openFully()
    }

    private fun load() {
        lifecycleScope.launch { adapter.show(repository.collections(), repository.collectionsHolding(quote.id)) }
    }

    private fun change(block: suspend () -> Unit) {
        lifecycleScope.launch {
            block()
            adapter.show(repository.collections(), repository.collectionsHolding(quote.id))
            setFragmentResult(RESULT, bundleOf())
        }
    }

    private class ChoiceAdapter(private val onChange: (CollectionSummary, Boolean) -> Unit) :
        RecyclerView.Adapter<ChoiceAdapter.Holder>() {

        class Holder(val row: ItemCollectionChoiceBinding) : RecyclerView.ViewHolder(row.root)

        private var collections: List<CollectionSummary> = emptyList()
        private var holding: Set<Long> = emptySet()

        fun show(collections: List<CollectionSummary>, holding: Set<Long>) {
            this.collections = collections
            this.holding = holding
            notifyDataSetChanged()
        }

        override fun getItemCount() = collections.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemCollectionChoiceBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val collection = collections[position]
            with(holder.row.choice) {
                text = collection.name
                isChecked = collection.id in holding
                setOnClickListener { onChange(collection, isChecked) }
            }
        }
    }

    companion object {
        /** Sent through the fragment manager it was shown with, after every change. */
        const val RESULT = "collections_changed"
        private const val ARG_QUOTE = "quote"

        fun show(manager: FragmentManager, quote: Quote) {
            if (manager.findFragmentByTag(RESULT) != null) return
            CollectionSheet().apply { arguments = bundleOf(ARG_QUOTE to quote) }.show(manager, RESULT)
        }
    }
}
