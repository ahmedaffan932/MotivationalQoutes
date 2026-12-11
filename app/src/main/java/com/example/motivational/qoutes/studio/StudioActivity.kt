package com.example.motivational.qoutes.studio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.databinding.ActivityStudioBinding
import com.example.motivational.qoutes.share.ShareActivity
import com.example.motivational.qoutes.ui.drawBehindBars
import com.example.motivational.qoutes.ui.padForBars
import com.example.motivational.qoutes.utils.Prefs
import kotlinx.coroutines.launch

/** Write your own words; the share screen then puts them on a card. */
class StudioActivity : AppCompatActivity() {
    private lateinit var binding: ActivityStudioBinding
    private val prefs by lazy { Prefs.get(this) }
    private val repository by lazy { QuoteRepository.get(this) }
    private val editing by lazy { intent.getLongExtra(EXTRA_ID, 0L).takeIf { it != 0L } }
    private var saving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindBars()
        super.onCreate(savedInstanceState)
        binding = ActivityStudioBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForBars(top = true, bottom = true, keyboard = true)

        binding.btnClose.setOnClickListener { finish() }
        binding.btnNext.setText(if (editing == null) R.string.studio_next else R.string.save)
        binding.btnNext.setOnClickListener { save() }
        binding.words.doAfterTextChanged { render() }
        if (savedInstanceState == null) fill()
        render()
    }

    private fun fill() {
        binding.author.setText(prefs.studioName)
        val id = editing ?: return
        lifecycleScope.launch {
            val quote = repository.byId(id)
            if (quote == null) {
                finish()
                return@launch
            }
            binding.words.setText(quote.text)
            binding.words.setSelection(binding.words.length())
            binding.author.setText(quote.author)
        }
    }

    private fun words() = tidy(binding.words.text)

    private fun render() {
        binding.btnNext.isEnabled = words().length >= MIN_LENGTH
        binding.btnNext.alpha = if (binding.btnNext.isEnabled) 1f else 0.4f
        binding.count.text = getString(R.string.studio_count, binding.words.length(), MAX_LENGTH)
    }

    private fun save() {
        if (saving || words().length < MIN_LENGTH) return
        saving = true
        val author = tidy(binding.author.text)
        prefs.studioName = author
        lifecycleScope.launch {
            val id = repository.saveOwn(words(), author, editing)
            if (editing == null) startActivity(ShareActivity.intent(this@StudioActivity, id, "studio"))
            finish()
        }
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val MIN_LENGTH = 3

        /** The same as android:maxLength in the layout; cards are tested with longer quotes. */
        private const val MAX_LENGTH = 300

        /** One paragraph without stray spaces; the cards break the lines themselves. */
        internal fun tidy(input: CharSequence?): String =
            input?.toString().orEmpty().replace(Regex("\\s+"), " ").trim()

        fun intent(context: Context): Intent = Intent(context, StudioActivity::class.java)

        fun edit(context: Context, id: Long): Intent = intent(context).putExtra(EXTRA_ID, id)
    }
}
