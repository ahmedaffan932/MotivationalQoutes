package com.example.motivational.qoutes.start

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.data.Topics
import com.example.motivational.qoutes.databinding.ActivityStartBinding
import com.example.motivational.qoutes.databinding.ItemStartTimeBinding
import com.example.motivational.qoutes.databinding.ItemTopicChipBinding
import com.example.motivational.qoutes.reminders.QuoteNotifier
import com.example.motivational.qoutes.reminders.ReminderScheduler
import com.example.motivational.qoutes.reminders.ReminderTimes
import com.example.motivational.qoutes.reminders.pickTime
import com.example.motivational.qoutes.ui.drawBehindBars
import com.example.motivational.qoutes.ui.padForBars
import com.example.motivational.qoutes.utils.Events
import com.example.motivational.qoutes.utils.Prefs
import com.example.motivational.qoutes.widget.QuoteWidgets
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

/**
 * The three first steps: topics, time, widget. Every one can be skipped. The menu opens the first
 * one on its own to change topics later.
 */
class StartActivity : AppCompatActivity() {
    private enum class Step { TOPICS, TIME, WIDGET }

    private class TimeRow(val label: Int, var minute: Int, var on: Boolean)

    private lateinit var binding: ActivityStartBinding
    private val prefs by lazy { Prefs.get(this) }
    private val topicsOnly by lazy { intent.getBooleanExtra(EXTRA_TOPICS_ONLY, false) }
    private val steps by lazy {
        when {
            topicsOnly -> listOf(Step.TOPICS)
            QuoteWidgets.canPin(this) -> listOf(Step.TOPICS, Step.TIME, Step.WIDGET)
            else -> listOf(Step.TOPICS, Step.TIME)
        }
    }
    private var index = 0
    private var widgetAsked = false
    private val times = listOf(
        TimeRow(R.string.start_morning, 8 * 60, true),
        TimeRow(R.string.start_midday, 13 * 60, false),
        TimeRow(R.string.start_evening, 21 * 60, false),
    )

    private val askPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) turnOnReminders()
            advance(if (granted) "done" else "denied")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindBars()
        super.onCreate(savedInstanceState)
        binding = ActivityStartBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForBars(top = true, bottom = true)

        savedInstanceState?.let(::restore)
        showTopics(savedInstanceState?.getStringArrayList(STATE_TOPICS) ?: prefs.topics)
        binding.btnSkip.setOnClickListener { if (topicsOnly) finish() else advance("skip") }
        binding.btnNext.setOnClickListener { next() }
        onBackPressedDispatcher.addCallback(this) {
            if (index > 0) {
                index--
                render()
            } else {
                close()
            }
        }
        render()
        showSample()
    }

    override fun onResume() {
        super.onResume()
        render() // the widget may have been added in the meantime
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP, index)
        outState.putBoolean(STATE_WIDGET_ASKED, widgetAsked)
        outState.putStringArrayList(STATE_TOPICS, ArrayList(chosenTopics()))
        outState.putIntArray(STATE_MINUTES, times.map { it.minute }.toIntArray())
        outState.putBooleanArray(STATE_ON, times.map { it.on }.toBooleanArray())
    }

    private fun restore(state: Bundle) {
        index = state.getInt(STATE_STEP).coerceIn(steps.indices)
        widgetAsked = state.getBoolean(STATE_WIDGET_ASKED)
        state.getIntArray(STATE_MINUTES)?.forEachIndexed { i, minute -> times[i].minute = minute }
        state.getBooleanArray(STATE_ON)?.forEachIndexed { i, on -> times[i].on = on }
    }

    private fun render() {
        val step = steps[index]
        binding.progress.text = getString(R.string.start_step, index + 1, steps.size)
        binding.progress.isInvisible = steps.size == 1
        binding.btnSkip.setText(if (topicsOnly) R.string.cancel else R.string.start_skip)
        binding.stepTopics.isVisible = step == Step.TOPICS
        binding.stepTime.isVisible = step == Step.TIME
        binding.stepWidget.isVisible = step == Step.WIDGET
        when (step) {
            Step.TOPICS -> binding.btnNext.setText(if (topicsOnly) R.string.done else R.string.start_continue)
            Step.TIME -> {
                // This is the one time the app asks; the reminder sheet stays away after it.
                prefs.reminderPromptShown = true
                showTimes()
            }
            Step.WIDGET -> binding.btnNext.setText(if (widgetDone()) R.string.done else R.string.add_widget)
        }
        binding.btnSkip.isInvisible = step == Step.WIDGET && widgetDone()
    }

    private fun next() {
        when (steps[index]) {
            Step.TOPICS -> {
                saveTopics()
                advance("done")
            }
            Step.TIME -> when {
                times.none { it.on } -> advance("none")
                Build.VERSION.SDK_INT >= 33 && !QuoteNotifier.canNotify(this) ->
                    askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> {
                    turnOnReminders()
                    advance("done")
                }
            }
            Step.WIDGET -> when {
                widgetDone() -> advance("done")
                QuoteWidgets.pin(this) -> {
                    widgetAsked = true
                    render()
                }
                else -> {
                    QuoteWidgets.offer(this)
                    advance("failed")
                }
            }
        }
    }

    /** Launchers show their own question and do not say what the answer was, so asking is enough. */
    private fun widgetDone() = widgetAsked || QuoteWidgets.count(this) > 0

    private fun advance(how: String) {
        Events.log(this, Events.START_STEP, "step" to steps[index].name.lowercase(), "how" to how)
        if (index == steps.lastIndex) {
            close()
        } else {
            index++
            render()
        }
    }

    private fun close() {
        if (!topicsOnly) {
            prefs.startPending = false
            Events.log(this, Events.START_DONE, "topics" to prefs.topics.size, "reminders" to prefs.remindersOn)
        }
        finish()
    }

    // --- topics -------------------------------------------------------------------------------

    private fun showTopics(chosen: List<String>) {
        for (topic in Topics.all) {
            val chip = ItemTopicChipBinding.inflate(layoutInflater, binding.topics, false).root
            chip.id = View.generateViewId()
            chip.setText(topic.title)
            chip.tag = topic.slug
            chip.isChecked = topic.slug in chosen
            chip.isSaveEnabled = false // the ids are new every time
            binding.topics.addView(chip)
        }
    }

    private fun chosenTopics(): List<String> =
        binding.topics.children.filterIsInstance<Chip>().filter { it.isChecked }.map { it.tag as String }.toList()

    private fun saveTopics() {
        prefs.topics = chosenTopics()
        Events.log(this, Events.TOPICS_CHOSEN, "count" to prefs.topics.size)
    }

    // --- reminders ----------------------------------------------------------------------------

    /** The pictures show a real quote: today's. */
    private fun showSample() {
        lifecycleScope.launch {
            val quote = QuoteRepository.get(this@StartActivity).today().firstOrNull() ?: return@launch
            binding.sampleQuote.text = quote.text
            binding.sampleAuthor.text = quote.author
            binding.sampleWidget.widgetQuote.text = quote.text
            binding.sampleWidget.widgetAuthor.text = quote.author
        }
    }

    private fun showTimes() {
        binding.times.removeAllViews()
        for (time in times) {
            val row = ItemStartTimeBinding.inflate(layoutInflater, binding.times, true)
            row.on.setText(time.label)
            row.on.isSaveEnabled = false
            row.on.isChecked = time.on
            row.on.setOnClickListener {
                time.on = row.on.isChecked
                showTimeButton()
            }
            row.time.text = ReminderTimes.format(this, time.minute)
            row.time.setOnClickListener {
                pickTime(this, supportFragmentManager, time.minute) { minute ->
                    time.minute = minute
                    time.on = true
                    showTimes()
                }
            }
        }
        showTimeButton()
    }

    private fun showTimeButton() =
        binding.btnNext.setText(if (times.any { it.on }) R.string.reminder_turn_on else R.string.start_continue)

    private fun turnOnReminders() {
        prefs.reminderTimes = times.filter { it.on }.map { it.minute }
        prefs.remindersOn = true
        QuoteNotifier.ensureChannel(this)
        ReminderScheduler.sync(this)
        Events.log(this, Events.REMINDER_ON, "from" to "start", "times" to prefs.reminderTimes.size)
    }

    companion object {
        private const val EXTRA_TOPICS_ONLY = "topics_only"
        private const val STATE_STEP = "step"
        private const val STATE_WIDGET_ASKED = "widget_asked"
        private const val STATE_TOPICS = "topics"
        private const val STATE_MINUTES = "minutes"
        private const val STATE_ON = "on"

        fun firstSteps(context: Context): Intent = Intent(context, StartActivity::class.java)

        fun topicsOnly(context: Context): Intent = firstSteps(context).putExtra(EXTRA_TOPICS_ONLY, true)
    }
}
