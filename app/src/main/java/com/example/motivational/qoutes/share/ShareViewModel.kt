package com.example.motivational.qoutes.share

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateUtils
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.Quote
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.data.Week
import com.example.motivational.qoutes.utils.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

class ShareViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val prefs = Prefs.get(application)
    private val renderer = CardRenderer(application)
    private val _quote = MutableLiveData<Quote?>()
    private val _preview = MutableLiveData<Bitmap>()
    private var drawing: Job? = null

    val quote: LiveData<Quote?> = _quote
    val preview: LiveData<Bitmap> = _preview

    var photo: Bitmap? = null
        private set
    var design: CardDesign = CardDesigns.find(prefs.lastDesign)?.takeUnless { it.usesOwnPhoto }
        ?: CardDesigns.default
        private set
    var size: CardSize = CardSize.STORY
        private set

    /** Until someone picks a size, each app gets the size that suits it. */
    var sizeChosen = false
        private set

    private var recap: CardRecap? = null
    private var week: Week? = null

    fun load(quoteId: Long) {
        if (_quote.value != null) return
        viewModelScope.launch {
            _quote.value = QuoteRepository.get(app).byId(quoteId)
            redraw()
        }
    }

    /** The weekly card: numbers on top, and a quote that can be opened from the link. */
    fun loadWeek() {
        if (_quote.value != null) return
        viewModelScope.launch {
            val found = QuoteRepository.get(app).recap()
            week = found?.week
            recap = found?.week?.let(::describe)
            _quote.value = found?.quote
            redraw()
        }
    }

    private fun describe(week: Week): CardRecap {
        val format = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR
        fun millis(date: LocalDate) = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return CardRecap(
            title = app.getString(R.string.my_week),
            dates = DateUtils.formatDateRange(app, millis(week.start), millis(week.today), format),
            stats = listOf(
                CardRecap.Stat(week.daysRead.toString(), app.getString(R.string.stat_days)),
                CardRecap.Stat(week.read.toString(), app.getString(R.string.stat_read)),
                CardRecap.Stat(week.saved.toString(), app.getString(R.string.stat_saved)),
                CardRecap.Stat(week.streak.current.toString(), app.getString(R.string.stat_streak)),
            ),
        )
    }

    /** A card went to another app. */
    fun shared() {
        prefs.cardsShared += 1
        viewModelScope.launch { QuoteRepository.get(app).markShared() }
    }

    fun choose(design: CardDesign) {
        this.design = design
        prefs.lastDesign = design.id
        redraw()
    }

    /** A film instead of a picture. */
    var asVideo = false

    private var film: Film? = null

    private class Film(val key: String, val file: File, val uri: Uri)

    /** Made once for each quote and design, because it takes a few seconds. */
    suspend fun video(): Uri = filmOf().uri

    suspend fun videoFile(): File = filmOf().file

    private suspend fun filmOf(): Film {
        val quote = checkNotNull(_quote.value)
        // The user's own photo can change behind the same design.
        val key = fileName(CardSize.STORY) + if (design.usesOwnPhoto) "_${photo?.generationId}" else ""
        film?.takeIf { it.key == key && it.file.exists() }?.let { return it }
        return withContext(Dispatchers.Default) {
            val layers = renderer.layers(
                textOf(quote), design, CardSize.STORY, photo.takeIf { design.usesOwnPhoto }
            )
            val (file, uri) = CardFiles.videoForSharing(app, key)
            CardVideo.encode(layers, file) { isActive }
            Film(key, file, uri)
        }.also { film = it }
    }

    fun choose(size: CardSize) {
        sizeChosen = true
        if (size == this.size) return
        this.size = size
        redraw()
    }

    /** False when the picked file could not be read as an image. */
    suspend fun usePhoto(uri: Uri): Boolean {
        val decoded = try {
            withContext(Dispatchers.IO) { CardFiles.decodePhoto(app, uri) }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } ?: return false
        photo = decoded
        choose(CardDesigns.ownPhoto)
        return true
    }

    fun caption(channel: String): String {
        val quote = _quote.value ?: return ""
        val intro = week?.let {
            val days = app.resources.getQuantityString(R.plurals.days, it.daysRead, it.daysRead)
            app.resources.getQuantityString(R.plurals.week_caption, it.read, it.read, days) + "\n\n"
        }.orEmpty()
        return intro + quote.asText() + "\n\n" + ShareLinks.forQuote(quote.id, channel)
    }

    suspend fun thumbnail(design: CardDesign): Bitmap? {
        val quote = _quote.value ?: return null
        return withContext(Dispatchers.Default) {
            renderer.render(textOf(quote), design, CardSize.THUMBNAIL, photo.takeIf { design.usesOwnPhoto })
        }
    }

    suspend fun card(size: CardSize): Bitmap {
        val quote = checkNotNull(_quote.value)
        return withContext(Dispatchers.Default) {
            renderer.render(textOf(quote), design, size, photo.takeIf { design.usesOwnPhoto })
        }
    }

    suspend fun cardFile(size: CardSize): Uri {
        val card = card(size)
        return withContext(Dispatchers.IO) { CardFiles.forSharing(app, card, fileName(size)) }
    }

    fun fileName(size: CardSize): String {
        val quote = checkNotNull(_quote.value)
        val subject = week?.let { "week_${it.start}" }
            ?: if (quote.isOwn) "own_${-quote.id}" else "quote_${QuoteIds.encode(quote.id)}"
        return "${subject}_${design.id}_${size.name}"
    }

    private fun redraw() {
        if (_quote.value == null) return
        drawing?.cancel()
        drawing = viewModelScope.launch {
            val drawn: Bitmap = card(size)
            _preview.value = drawn
        }
    }

    private fun textOf(quote: Quote) =
        CardText(quote.text, quote.author, app.getString(R.string.app_name), recap)
}
