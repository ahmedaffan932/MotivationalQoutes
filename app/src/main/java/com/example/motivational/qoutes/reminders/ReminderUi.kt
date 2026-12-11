package com.example.motivational.qoutes.reminders

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentManager
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.databinding.SheetReminderBinding
import com.example.motivational.qoutes.ui.openFully
import com.example.motivational.qoutes.ui.padForBars
import com.example.motivational.qoutes.utils.Events
import com.example.motivational.qoutes.utils.Prefs
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat

internal fun pickTime(
    context: Context, manager: FragmentManager, minuteOfDay: Int, onPicked: (Int) -> Unit
) {
    val picker = MaterialTimePicker.Builder()
        .setTimeFormat(if (DateFormat.is24HourFormat(context)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
        .setHour(minuteOfDay / 60)
        .setMinute(minuteOfDay % 60)
        .setTitleText(R.string.reminder_switch)
        .build()
    picker.addOnPositiveButtonClickListener { onPicked(picker.hour * 60 + picker.minute) }
    picker.show(manager, "time")
}

/** Explains the daily quote before the system asks for permission. */
class ReminderSheet : BottomSheetDialogFragment() {
    private var minute = Prefs.DEFAULT_REMINDER

    private val askPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) turnOn() else dismissAllowingStateLoss()
        }

    override fun getTheme() = R.style.SheetTheme

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val binding = SheetReminderBinding.inflate(inflater, container, false)
        binding.root.padForBars(bottom = true)
        minute = savedInstanceState?.getInt(STATE_MINUTE) ?: Prefs.get(requireContext()).reminderTimes.first()
        binding.time.text = ReminderTimes.format(requireContext(), minute)
        binding.time.setOnClickListener {
            pickTime(requireContext(), childFragmentManager, minute) {
                minute = it
                binding.time.text = ReminderTimes.format(requireContext(), it)
            }
        }
        binding.btnNotNow.setOnClickListener { dismiss() }
        binding.btnTurnOn.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else turnOn()
        }
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        openFully()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_MINUTE, minute)
    }

    private fun turnOn() {
        val context = requireContext()
        val prefs = Prefs.get(context)
        prefs.reminderTimes = listOf(minute)
        prefs.remindersOn = true
        QuoteNotifier.ensureChannel(context)
        ReminderScheduler.sync(context)
        Events.log(context, Events.REMINDER_ON, "from" to "offer", "hour" to minute / 60)
        val time = ReminderTimes.format(context, minute)
        Toast.makeText(context, context.getString(R.string.reminder_on_toast, time), Toast.LENGTH_SHORT).show()
        dismissAllowingStateLoss()
    }

    private companion object {
        const val STATE_MINUTE = "minute"
    }
}
