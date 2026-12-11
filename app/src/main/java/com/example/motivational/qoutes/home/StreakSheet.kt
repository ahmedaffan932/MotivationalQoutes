package com.example.motivational.qoutes.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.QuoteRepository
import com.example.motivational.qoutes.data.Week
import com.example.motivational.qoutes.databinding.ItemDayBinding
import com.example.motivational.qoutes.databinding.ItemStatBinding
import com.example.motivational.qoutes.databinding.SheetStreakBinding
import com.example.motivational.qoutes.share.ShareActivity
import com.example.motivational.qoutes.ui.openFully
import com.example.motivational.qoutes.ui.padForBars
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Locale

/** The streak and this week. On Sundays it opens by itself as the recap. */
class StreakSheet : BottomSheetDialogFragment() {
    private val isRecap get() = requireArguments().getBoolean(ARG_RECAP)

    override fun getTheme() = R.style.SheetTheme

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        SheetStreakBinding.inflate(inflater, container, false).root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = SheetStreakBinding.bind(view)
        binding.root.padForBars(bottom = true)
        binding.btnShareWeek.setOnClickListener {
            startActivity(ShareActivity.weekIntent(requireContext(), if (isRecap) "sunday" else "streak"))
            dismiss()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            show(binding, QuoteRepository.get(requireContext()).week())
        }
    }

    override fun onStart() {
        super.onStart()
        openFully()
    }

    private fun show(binding: SheetStreakBinding, week: Week) {
        val streak = week.streak
        binding.title.text = when {
            isRecap -> getString(R.string.your_week)
            streak.current == 0 -> getString(R.string.streak_none)
            else -> resources.getQuantityString(R.plurals.streak_days, streak.current, streak.current)
        }
        binding.hint.isVisible = !isRecap
        binding.hint.setText(if (streak.today) R.string.streak_kept else R.string.streak_open)
        binding.best.isVisible = streak.best > 0
        binding.best.text = resources.getQuantityString(R.plurals.streak_best, streak.best, streak.best)
        binding.btnShareWeek.isVisible = week.worthSharing

        binding.days.removeAllViews()
        for (i in 0L until 7L) {
            val date = week.start.plusDays(i)
            val read = (week.days[date]?.read ?: 0) > 0
            val day = ItemDayBinding.inflate(layoutInflater, binding.days, true)
            day.dot.isActivated = read
            if (read) day.dot.setImageResource(R.drawable.ic_check)
            day.dot.setColorFilter(requireContext().getColor(R.color.black))
            day.label.text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            if (date == week.today) day.label.setTextColor(requireContext().getColor(R.color.clr_dark_orange))
            val name = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
            day.root.contentDescription = getString(if (read) R.string.day_read else R.string.day_not_read, name)
        }

        binding.stats.removeAllViews()
        for ((label, value) in listOf(
            R.string.stat_read to week.read, R.string.stat_saved to week.saved, R.string.stat_shared to week.shared
        )) {
            val stat = ItemStatBinding.inflate(layoutInflater, binding.stats, true)
            stat.value.text = value.toString()
            stat.label.setText(label)
        }
    }

    companion object {
        const val TAG = "streak"
        private const val ARG_RECAP = "recap"

        fun of(recap: Boolean) = StreakSheet().apply { arguments = bundleOf(ARG_RECAP to recap) }
    }
}
