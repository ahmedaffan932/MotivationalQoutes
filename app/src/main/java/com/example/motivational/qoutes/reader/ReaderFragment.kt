package com.example.motivational.qoutes.reader

import android.content.res.ColorStateList
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.widget.ViewPager2
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteDatabase
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.data.Streak
import com.example.motivational.qoutes.data.Topics
import com.example.motivational.qoutes.data.WeekTheme
import com.example.motivational.qoutes.databinding.FragmentReaderBinding
import com.example.motivational.qoutes.home.CollectionSheet
import com.example.motivational.qoutes.share.ShareActivity
import com.example.motivational.qoutes.ui.Backdrops
import com.example.motivational.qoutes.ui.QuotePageAdapter
import com.example.motivational.qoutes.ui.padForBars
import com.example.motivational.qoutes.utils.Clipboard
import com.example.motivational.qoutes.utils.GuidesDialog
import com.example.motivational.qoutes.utils.Prefs
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/** Reading: one quote per page, swipe up for the next. The home screen and every list open in this. */
class ReaderFragment : Fragment() {

    /** What the home screen adds around the reader. */
    interface Host {
        fun openMenu()
        fun openStreak()
    }

    private var views: FragmentReaderBinding? = null
    private val binding get() = checkNotNull(views)
    private val model: FeedViewModel by viewModels()
    private val prefs by lazy { Prefs.get(requireContext()) }
    private val request by lazy { requireArguments().toRequest() }
    private val isHome get() = request.kind == FeedRequest.Kind.HOME
    private var pages: QuotePageAdapter? = null
    private var shownGeneration = -1
    private var backdrop = 0
    private var speech: TextToSpeech? = null
    private var speechReady = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        FragmentReaderBinding.inflate(inflater, container, false).also { views = it }.root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.topBar.padForBars(top = true)
        // On the home screen the tabs below already keep clear of the navigation bar.
        if (!isHome) binding.actions.padForBars(bottom = true)

        // The home screen has another photo every day; a quote always opens with the same one.
        val photo = if (isHome) LocalDate.now().toEpochDay() else request.quoteId
        backdrop = savedInstanceState?.getInt(STATE_BACKDROP) ?: Backdrops.indexFor(photo)
        binding.background.setImageResource(Backdrops.at(backdrop))
        setUpTopBar()

        binding.btnFav.setOnClickListener { current()?.let(::toggleFavourite) }
        binding.btnCollect.setOnClickListener { current()?.let(::collect) }
        binding.btnListen.setOnClickListener { current()?.let { listen(it.text) } }
        binding.btnCopy.setOnClickListener { current()?.let(::copy) }
        binding.btnShare.setOnClickListener {
            current()?.let { share(it, if (isHome) "home" else "reader") }
        }
        binding.actions.isVisible = false

        pages = null
        shownGeneration = -1
        binding.pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (pages == null) return
                model.shown(position)
                showFavouriteState()
            }
        })

        childFragmentManager.setFragmentResultListener(CollectionSheet.RESULT, viewLifecycleOwner) { _, _ ->
            model.refresh()
        }
        model.quotes.observe(viewLifecycleOwner, ::showQuotes)
        model.favourites.observe(viewLifecycleOwner) { showFavouriteState() }
        model.streak.observe(viewLifecycleOwner, ::showStreak)
        model.load(request)
    }

    override fun onStart() {
        super.onStart()
        model.refresh()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        if (hidden) speech?.stop() else model.refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_BACKDROP, backdrop)
    }

    override fun onStop() {
        speech?.stop()
        super.onStop()
    }

    override fun onDestroyView() {
        speech?.shutdown()
        speech = null
        speechReady = false
        binding.pager.adapter = null
        pages = null
        views = null
        super.onDestroyView()
    }

    private fun setUpTopBar() {
        val host = activity as? Host
        binding.heading.text = heading()
        if (!isHome || host == null) {
            binding.btnLead.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
            return
        }
        binding.btnLead.setImageResource(R.drawable.ic_menu)
        binding.btnLead.contentDescription = getString(R.string.open_menu)
        binding.btnLead.setOnClickListener { host.openMenu() }
        binding.streakChip.setOnClickListener { host.openStreak() }
    }

    private fun showQuotes(quotes: List<Quote>) {
        val none = quotes.isEmpty()
        binding.empty.isVisible = none
        binding.actions.isVisible = !none
        if (none) {
            binding.emptyText.setText(
                when {
                    QuoteDatabase.isMissing -> R.string.no_space
                    request.kind == FeedRequest.Kind.FAVOURITES -> R.string.no_favourites
                    else -> R.string.no_quotes
                }
            )
            binding.emptyLottie.playAnimation()
            return
        }
        val adapter = pages
        if (adapter != null && shownGeneration == model.generation) {
            adapter.extend(quotes)
            return
        }
        shownGeneration = model.generation
        val start = model.position // attaching an adapter can report page 0 first
        pages = QuotePageAdapter(quotes, ::nextBackdrop, ::copy)
        binding.pager.adapter = pages
        binding.pager.setCurrentItem(start, false)
        model.shown(start)
        showFavouriteState()
        showGuideOnce()
    }

    private fun current(): Quote? = pages?.quotes?.getOrNull(binding.pager.currentItem)

    private fun showFavouriteState() {
        val favourite = current()?.id in model.favourites.value.orEmpty()
        binding.btnFav.setImageResource(if (favourite) R.drawable.ic_heart else R.drawable.ic_heart_outline)
        binding.btnFav.setColorFilter(
            requireContext().getColor(if (favourite) R.color.clr_dark_orange else R.color.white)
        )
        binding.btnFav.contentDescription =
            getString(if (favourite) R.string.remove_favourite else R.string.add_favourite)
    }

    private fun showStreak(streak: Streak) {
        if (!isHome) return
        binding.streakChip.isVisible = streak.current > 0
        binding.streakChip.text = streak.current.toString()
        // Grey until today's quote has been read, so there is a reason to look.
        val flame = requireContext().getColor(if (streak.today) R.color.clr_dark_orange else R.color.grey_400)
        TextViewCompat.setCompoundDrawableTintList(binding.streakChip, ColorStateList.valueOf(flame))
        binding.streakChip.contentDescription = getString(
            R.string.streak_chip, resources.getQuantityString(R.plurals.days, streak.current, streak.current)
        )
    }

    private fun toggleFavourite(quote: Quote) {
        val adding = quote.id !in model.favourites.value.orEmpty()
        model.toggleFavourite(quote) { removed -> offerUndo(removed) }
        if (adding) snack(R.string.saved_send_it, R.string.share) { share(quote, "favourite") }
    }

    private fun offerUndo(removed: QuoteRepository.Removed) {
        if (views != null) snack(R.string.removed_favourite, R.string.undo) { model.restore(removed) }
    }

    private fun collect(quote: Quote) = CollectionSheet.show(childFragmentManager, quote)

    private fun share(quote: Quote, from: String) =
        startActivity(ShareActivity.intent(requireContext(), quote.id, from))

    private fun nextBackdrop() {
        backdrop += 1
        binding.background.setImageResource(Backdrops.at(backdrop))
    }

    private fun copy(quote: Quote) {
        Clipboard.copy(requireContext(), quote.asText())
        snack(R.string.quote_copied)
    }

    private fun snack(message: Int, action: Int = 0, run: () -> Unit = {}) {
        val length = if (action == 0) Snackbar.LENGTH_SHORT else Snackbar.LENGTH_LONG
        Snackbar.make(binding.root, message, length).setAnchorView(binding.actions).apply {
            if (action != 0) setAction(action) { run() }
            show()
        }
    }

    private fun listen(text: String) {
        if (speechReady) {
            speech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "quote")
            return
        }
        if (speech != null) return // still starting
        val context = requireContext().applicationContext
        speech = TextToSpeech(context) { status ->
            // Can answer on another thread, and after this screen is gone.
            lifecycleScope.launch {
                val engine = speech ?: return@launch
                val language = if (status == TextToSpeech.SUCCESS) engine.setLanguage(Locale.ENGLISH)
                else TextToSpeech.LANG_NOT_SUPPORTED
                if (language >= TextToSpeech.LANG_AVAILABLE) {
                    speechReady = true
                    engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "quote")
                } else {
                    engine.shutdown()
                    speech = null
                    Toast.makeText(context, R.string.listen_unavailable, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showGuideOnce() {
        // A new install is about to be asked about topics; the hints would be in the way.
        if (prefs.guideSeen || prefs.startPending) return
        prefs.guideSeen = true
        val activity = requireActivity()
        GuidesDialog(activity, "handClick.json", getString(R.string.handClickString)).apply {
            setOnDismissListener {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    GuidesDialog(activity, "slide.json", activity.getString(R.string.slideString)).show()
                }
            }
            show()
        }
    }

    private fun heading(): String = when (request.kind) {
        FeedRequest.Kind.HOME -> getString(R.string.tab_feed)
        FeedRequest.Kind.WEEK -> getString(
            R.string.week_theme_heading,
            Topics.find(WeekTheme.slugFor(LocalDate.now()))?.let { getString(it.title) }.orEmpty()
        )
        FeedRequest.Kind.TOPIC -> Topics.find(request.arg)?.let { getString(it.title) } ?: request.arg
        FeedRequest.Kind.FAVOURITES -> getString(R.string.my_favourites)
        FeedRequest.Kind.COLLECTION -> requireArguments().getString(ARG_TITLE).orEmpty()
        FeedRequest.Kind.OWN -> getString(R.string.own_quotes)
        FeedRequest.Kind.TODAY -> getString(R.string.todays_quotes)
        FeedRequest.Kind.SEARCH -> "“${request.arg}”"
        FeedRequest.Kind.SINGLE -> getString(R.string.app_name)
    }

    companion object {
        private const val ARG_KIND = "kind"
        private const val ARG_ARG = "arg"
        private const val ARG_QUOTE_ID = "quote_id"
        private const val ARG_TITLE = "title"
        private const val STATE_BACKDROP = "backdrop"

        fun home() = of(FeedRequest(FeedRequest.Kind.HOME))

        fun of(request: FeedRequest, title: String? = null) = ReaderFragment().apply {
            arguments = bundleOf(
                ARG_KIND to request.kind.name,
                ARG_ARG to request.arg,
                ARG_QUOTE_ID to request.quoteId,
                ARG_TITLE to title,
            )
        }

        private fun Bundle.toRequest() = FeedRequest(
            kind = FeedRequest.Kind.entries.firstOrNull { it.name == getString(ARG_KIND) }
                ?: FeedRequest.Kind.TODAY,
            arg = getString(ARG_ARG).orEmpty(),
            quoteId = getLong(ARG_QUOTE_ID, 0L),
        )
    }
}
