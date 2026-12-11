package com.example.motivational.qoutes.reader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteDatabase
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.data.Streak
import com.example.motivational.qoutes.utils.Events
import com.example.motivational.qoutes.utils.Prefs
import com.example.motivational.qoutes.widget.QuoteWidgets
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Which quotes the reader shows, and which of them comes first. */
data class FeedRequest(val kind: Kind, val arg: String = "", val quoteId: Long = 0L) {
    enum class Kind { HOME, WEEK, TOPIC, FAVOURITES, COLLECTION, OWN, TODAY, SEARCH, SINGLE }
}

class FeedViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val prefs = Prefs.get(application)
    private val repository = QuoteRepository.get(application)

    private val _quotes = MutableLiveData<List<Quote>>()
    private val _favourites = MutableLiveData<Set<Long>>(emptySet())
    private val _streak = MutableLiveData<Streak>()

    val quotes: LiveData<List<Quote>> = _quotes
    val favourites: LiveData<Set<Long>> = _favourites
    val streak: LiveData<Streak> = _streak

    /** The page on screen. Kept here so it survives a rotation. */
    var position = 0
        private set

    /** Goes up when the list was replaced rather than extended, and the reader has to start over. */
    var generation = 0
        private set

    private var request: FeedRequest? = null
    private var home: HomeState? = null
    private var waiting: List<Long> = emptyList()
    private var more: Job? = null
    private var lastShown = 0L

    private data class HomeState(val day: LocalDate, val topics: List<String>)

    private fun homeNow() = HomeState(LocalDate.now(), prefs.topics)

    fun load(request: FeedRequest) {
        if (request == this.request) return
        this.request = request
        if (request.kind == FeedRequest.Kind.HOME) {
            loadHome()
            return
        }
        viewModelScope.launch {
            val found = quotesFor(request)
            position = found.indexOfFirst { it.id == request.quoteId }.coerceAtLeast(0)
            _favourites.value = repository.favouriteIds()
            generation++
            _quotes.value = found
        }
    }

    /** Call whenever the reader comes back on screen: other screens can change favourites, topics and the day. */
    fun refresh() {
        val request = request ?: return
        if (request.kind == FeedRequest.Kind.HOME) {
            viewModelScope.launch { _streak.value = repository.streak() }
            if (_quotes.value?.isEmpty() == true) {
                // There was no space for the library. Maybe there is now.
                QuoteDatabase.retryIfMissing()
                loadHome()
                return
            }
            if (home != null && home != homeNow()) {
                loadHome()
                return
            }
        }
        if (_quotes.value != null) viewModelScope.launch { _favourites.value = repository.favouriteIds() }
    }

    private fun loadHome() {
        val state = homeNow()
        home = state
        more?.cancel()
        more = viewModelScope.launch {
            // Today's quotes come from one quick query, so there is something to read at once.
            val today = repository.unseenToday(state.day)
            position = 0
            generation++
            _favourites.value = repository.favouriteIds()
            if (today.isNotEmpty()) _quotes.value = today
            waiting = repository.homeFeed(state.day)
            val all = today + nextPage()
            _quotes.value = all.ifEmpty { repository.today(state.day) }
        }
    }

    private suspend fun nextPage(): List<Quote> {
        val ids = waiting.take(PAGE)
        waiting = waiting.drop(PAGE)
        return repository.byIds(ids)
    }

    /** A page is on screen: it counts as read, and near the end more are fetched. */
    fun shown(position: Int) {
        val quotes = _quotes.value ?: return
        val quote = quotes.getOrNull(position) ?: return
        this.position = position
        if (quote.id == lastShown) return
        lastShown = quote.id
        if (prefs.quotesOpened == 0) Events.log(app, Events.FIRST_QUOTE_SEEN)
        prefs.quotesOpened += 1
        viewModelScope.launch {
            repository.markRead(quote)?.let { streak ->
                _streak.value = streak
                Events.log(app, Events.STREAK_DAY, "days" to streak.current)
            }
        }
        if (waiting.isNotEmpty() && position >= quotes.size - NEAR_END && more?.isActive != true) {
            more = viewModelScope.launch {
                val next = nextPage()
                _quotes.value = _quotes.value.orEmpty() + next
            }
        }
    }

    /** Returns through [onRemoved] what is needed to undo a removal. */
    fun toggleFavourite(quote: Quote, onRemoved: (QuoteRepository.Removed) -> Unit) {
        val ids = _favourites.value.orEmpty()
        val adding = quote.id !in ids
        _favourites.value = if (adding) ids + quote.id else ids - quote.id
        viewModelScope.launch {
            if (adding) repository.addFavourite(quote)
            else repository.removeFavourite(quote.id)?.let(onRemoved)
            QuoteWidgets.refresh(app) // its heart may belong to this quote
        }
    }

    fun restore(removed: QuoteRepository.Removed) {
        viewModelScope.launch {
            repository.restore(removed)
            _favourites.value = repository.favouriteIds()
        }
    }

    private suspend fun quotesFor(request: FeedRequest): List<Quote> = when (request.kind) {
        FeedRequest.Kind.HOME -> emptyList() // loadHome
        FeedRequest.Kind.WEEK -> repository.weekTheme()
        FeedRequest.Kind.TOPIC -> repository.byTopic(request.arg)
        FeedRequest.Kind.FAVOURITES -> repository.favourites()
        FeedRequest.Kind.COLLECTION -> repository.collectionQuotes(request.arg.toLongOrNull() ?: 0L)
        FeedRequest.Kind.OWN -> repository.ownQuotes()
        FeedRequest.Kind.TODAY -> repository.today()
        FeedRequest.Kind.SEARCH -> repository.search(request.arg)
        FeedRequest.Kind.SINGLE -> {
            val quote = repository.byId(request.quoteId)
            if (quote == null) repository.today()
            else listOf(quote) + quote.primaryTopic
                ?.let { repository.byTopic(it) }.orEmpty()
                .filter { it.id != quote.id }
        }
    }

    private companion object {
        const val PAGE = 40
        const val NEAR_END = 10
    }
}
