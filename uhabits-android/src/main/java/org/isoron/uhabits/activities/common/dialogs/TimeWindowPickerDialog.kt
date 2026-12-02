/*
 * Copyright (C) 2016-2025 Álinson Santos Xavier <git@axavier.org>
 *
 * This file is part of Loop Habit Tracker.
 *
 * Loop Habit Tracker is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at your
 * option) any later version.
 *
 * Loop Habit Tracker is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program. If not, see <http://www.gnu.org/licenses/>.
 */
package org.isoron.uhabits.activities.common.dialogs

import android.app.Dialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialogFragment
import org.isoron.uhabits.R
import org.isoron.uhabits.core.models.HabitSchedule
import org.isoron.uhabits.databinding.DialogTimeWindowPickerBinding
import org.isoron.uhabits.utils.formatTime

class TimeWindowPickerDialog(
    private var count: Int = 3,
    private var startHour: Int = 9,
    private var startMin: Int = 0,
    private var endHour: Int = 21,
    private var endMin: Int = 0
) : AppCompatDialogFragment() {

    private var _binding: DialogTimeWindowPickerBinding? = null
    private val binding get() = _binding!!

    var onSchedulePicked: (HabitSchedule.TimeWindow) -> Unit = {}

    constructor() : this(3, 9, 0, 21, 0)

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        _binding = DialogTimeWindowPickerBinding.inflate(LayoutInflater.from(requireActivity()))

        binding.countInput.setText(count.toString())
        updateTimePickers()
        updateIntervalLabel()

        binding.countInput.setOnFocusChangeListener { _, _ -> updateIntervalLabel() }

        binding.startTimePicker.setOnClickListener {
            showTimePicker(startHour, startMin) { h, m ->
                startHour = h; startMin = m
                updateTimePickers()
                updateIntervalLabel()
            }
        }

        binding.endTimePicker.setOnClickListener {
            showTimePicker(endHour, endMin) { h, m ->
                endHour = h; endMin = m
                updateTimePickers()
                updateIntervalLabel()
            }
        }

        return AlertDialog.Builder(requireActivity())
            .setTitle(R.string.freq_type_time_window)
            .setView(binding.root)
            .setPositiveButton(R.string.save) { _, _ -> onSave() }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
    }

    private fun showTimePicker(hour: Int, minute: Int, onSet: (Int, Int) -> Unit) {
        val is24h = DateFormat.is24HourFormat(requireActivity())
        // Use plain android.app.TimePickerDialog (not a fragment) to avoid nested-dialog issues
        TimePickerDialog(requireActivity(), { _, h, m -> onSet(h, m) }, hour, minute, is24h).show()
    }

    private fun updateTimePickers() {
        binding.startTimePicker.text = formatTime(requireContext(), startHour, startMin) ?: "?"
        binding.endTimePicker.text = formatTime(requireContext(), endHour, endMin) ?: "?"
    }

    private fun updateIntervalLabel() {
        val n = binding.countInput.text.toString().toIntOrNull() ?: count
        val schedule = HabitSchedule.TimeWindow(n, startHour, startMin, endHour, endMin)
        val mins = schedule.intervalMinutes
        binding.intervalLabel.text = if (n <= 1 || mins <= 0) "" else
            getString(R.string.interval, formatInterval(mins))
    }

    private fun formatInterval(minutes: Int): String {
        return if (minutes >= 60) {
            val h = minutes / 60
            val m = minutes % 60
            if (m == 0) "${h}h" else "${h}h ${m}min"
        } else {
            "${minutes}min"
        }
    }

    private fun onSave() {
        val n = binding.countInput.text.toString().toIntOrNull()?.coerceAtLeast(1) ?: 1
        onSchedulePicked(HabitSchedule.TimeWindow(n, startHour, startMin, endHour, endMin))
    }

    override fun onResume() {
        super.onResume()
        updateTimePickers()
        updateIntervalLabel()
    }
}
