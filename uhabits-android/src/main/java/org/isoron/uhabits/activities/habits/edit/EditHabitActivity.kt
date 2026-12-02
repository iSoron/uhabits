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

package org.isoron.uhabits.activities.habits.edit

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Resources
import android.os.Bundle
import android.text.Html
import android.text.Spanned
import android.text.format.DateFormat
import android.view.View
import android.widget.ArrayAdapter
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.DialogFragment
import com.android.datetimepicker.time.RadialPickerLayout
import com.android.datetimepicker.time.TimePickerDialog
import org.isoron.platform.gui.toInt
import org.isoron.platform.time.getToday
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.AndroidThemeSwitcher
import org.isoron.uhabits.activities.common.dialogs.ColorPickerDialogFactory
import org.isoron.uhabits.activities.common.dialogs.FrequencyPickerDialog
import org.isoron.uhabits.activities.common.dialogs.TimeWindowPickerDialog
import org.isoron.uhabits.activities.common.dialogs.WeekdayPickerDialog
import org.isoron.uhabits.core.commands.CommandRunner
import org.isoron.uhabits.core.commands.CreateHabitCommand
import org.isoron.uhabits.core.commands.EditHabitCommand
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitSchedule
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.NumericalHabitType
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.models.Reminder
import org.isoron.uhabits.core.models.WeekdayList
import org.isoron.uhabits.databinding.ActivityEditHabitBinding
import org.isoron.uhabits.utils.applyBottomInset
import org.isoron.uhabits.utils.applyRootViewInsets
import org.isoron.uhabits.utils.applyToolbarInsets
import org.isoron.uhabits.utils.dismissCurrentAndShow
import org.isoron.uhabits.utils.formatTime
import org.isoron.uhabits.utils.toFormattedString

fun formatFrequency(freqNum: Int, freqDen: Int, resources: Resources) = when {
    freqNum == 1 && (freqDen == 30 || freqDen == 31) -> resources.getString(R.string.every_month)
    freqDen == 30 || freqDen == 31 -> resources.getString(R.string.x_times_per_month, freqNum)
    freqNum == 1 && freqDen == 1 -> resources.getString(R.string.every_day)
    freqNum == 1 && freqDen == 7 -> resources.getString(R.string.every_week)
    freqNum == 1 && freqDen > 1 -> resources.getString(R.string.every_x_days, freqDen)
    freqDen == 7 -> resources.getString(R.string.x_times_per_week, freqNum)
    else -> resources.getString(R.string.x_times_per_y_days, freqNum, freqDen)
}

class EditHabitActivity : AppCompatActivity() {

    private lateinit var themeSwitcher: AndroidThemeSwitcher
    private lateinit var binding: ActivityEditHabitBinding
    private lateinit var commandRunner: CommandRunner

    var habitId = -1L
    lateinit var habitType: HabitType
    var unit = ""
    var color = PaletteColor(11)
    var androidColor = 0

    // Simple frequency
    var freqNum = 1
    var freqDen = 1

    // Reminder (Simple type: hour/min; new types: hour=-1 means "on, time from schedule")
    var reminderHour = -1
    var reminderMin = -1
    var reminderDays: WeekdayList = WeekdayList.EVERY_DAY

    var targetType = NumericalHabitType.AT_LEAST

    // Extended schedule state
    var scheduleType: Int = HabitSchedule.TYPE_SIMPLE

    // Time-window schedule state
    var freqWindowCount: Int = 3
    var freqWindowStartHour: Int = 9
    var freqWindowStartMin: Int = 0
    var freqWindowEndHour: Int = 21
    var freqWindowEndMin: Int = 0

    // Pattern schedule state
    var patternSegNums: IntArray = intArrayOf(1)
    var patternSegDens: IntArray = intArrayOf(1)
    var patternSegDurs: IntArray = intArrayOf(7)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        val component = (application as HabitsApplication).component
        themeSwitcher = AndroidThemeSwitcher(this, component.preferences)
        themeSwitcher.apply()

        binding = ActivityEditHabitBinding.inflate(layoutInflater)
        binding.root.applyRootViewInsets()
        binding.root.applyBottomInset()
        binding.toolbar.applyToolbarInsets()
        setContentView(binding.root)

        if (intent.hasExtra("habitId")) {
            binding.toolbar.title = getString(R.string.edit_habit)
            habitId = intent.getLongExtra("habitId", -1)
            val habit = component.habitList.getById(habitId)!!
            habitType = habit.type
            color = habit.color
            targetType = habit.targetType
            habit.reminder?.let {
                reminderHour = it.hour
                reminderMin = it.minute
                reminderDays = it.days
            }
            binding.nameInput.setText(habit.name)
            binding.questionInput.setText(habit.question)
            binding.notesInput.setText(habit.description)
            binding.categoryInput.setText(habit.category)
            binding.unitInput.setText(habit.unit)
            binding.targetInput.setText(habit.targetValue.toString())

            when (val sched = habit.schedule) {
                is HabitSchedule.TimeWindow -> {
                    scheduleType = HabitSchedule.TYPE_TIME_WINDOW
                    freqWindowCount = sched.count
                    freqWindowStartHour = sched.startHour
                    freqWindowStartMin = sched.startMin
                    freqWindowEndHour = sched.endHour
                    freqWindowEndMin = sched.endMin
                }
                is HabitSchedule.Pattern -> {
                    scheduleType = HabitSchedule.TYPE_PATTERN
                    patternSegNums = sched.segments.map { it.freqNum }.toIntArray()
                    patternSegDens = sched.segments.map { it.freqDen }.toIntArray()
                    patternSegDurs = sched.segments.map { it.durationDays }.toIntArray()
                }
                null -> {
                    scheduleType = HabitSchedule.TYPE_SIMPLE
                    freqNum = habit.frequency.numerator
                    freqDen = habit.frequency.denominator
                }
            }
        } else {
            habitType = HabitType.fromInt(intent.getIntExtra("habitType", HabitType.YES_NO.value))
        }

        if (state != null) {
            habitId = state.getLong("habitId")
            habitType = HabitType.fromInt(state.getInt("habitType"))
            color = PaletteColor(state.getInt("paletteColor"))
            freqNum = state.getInt("freqNum")
            freqDen = state.getInt("freqDen")
            reminderHour = state.getInt("reminderHour")
            reminderMin = state.getInt("reminderMin")
            reminderDays = WeekdayList(state.getInt("reminderDays"))
            scheduleType = state.getInt("scheduleType", HabitSchedule.TYPE_SIMPLE)
            freqWindowCount = state.getInt("freqWindowCount", 3)
            freqWindowStartHour = state.getInt("freqWindowStartHour", 9)
            freqWindowStartMin = state.getInt("freqWindowStartMin", 0)
            freqWindowEndHour = state.getInt("freqWindowEndHour", 21)
            freqWindowEndMin = state.getInt("freqWindowEndMin", 0)
            patternSegNums = state.getIntArray("patternSegNums") ?: intArrayOf(1)
            patternSegDens = state.getIntArray("patternSegDens") ?: intArrayOf(1)
            patternSegDurs = state.getIntArray("patternSegDurs") ?: intArrayOf(7)
        }

        updateColors()

        when (habitType) {
            HabitType.YES_NO -> {
                binding.unitOuterBox.visibility = View.GONE
                binding.targetOuterBox.visibility = View.GONE
                binding.targetTypeOuterBox.visibility = View.GONE
            }
            HabitType.NUMERICAL -> {
                binding.nameInput.hint = getString(R.string.measurable_short_example)
                binding.questionInput.hint = getString(R.string.measurable_question_example)
                binding.frequencyOuterBox.visibility = View.GONE
            }
        }

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        supportActionBar?.elevation = 10.0f

        val colorPickerDialogFactory = ColorPickerDialogFactory(this)
        binding.colorButton.setOnClickListener {
            val picker = colorPickerDialogFactory.create(color, themeSwitcher.currentTheme)
            picker.setListener { paletteColor ->
                this.color = paletteColor
                updateColors()
            }
            picker.dismissCurrentAndShow(supportFragmentManager, "colorPicker")
        }

        populateFrequency()
        binding.booleanFrequencyPicker.setOnClickListener { showScheduleTypePicker() }

        populateTargetType()
        binding.targetTypePicker.setOnClickListener {
            val builder = AlertDialog.Builder(this)
            val arrayAdapter = ArrayAdapter<String>(this, android.R.layout.select_dialog_item)
            arrayAdapter.add(getString(R.string.target_type_at_least))
            arrayAdapter.add(getString(R.string.target_type_at_most))
            builder.setAdapter(arrayAdapter) { dialog, which ->
                targetType = when (which) {
                    0 -> NumericalHabitType.AT_LEAST
                    else -> NumericalHabitType.AT_MOST
                }
                populateTargetType()
                dialog.dismiss()
            }
            val dialog = builder.create()
            dialog.dismissCurrentAndShow()
        }

        binding.numericalFrequencyPicker.setOnClickListener {
            val builder = AlertDialog.Builder(this)
            val arrayAdapter = ArrayAdapter<String>(this, android.R.layout.select_dialog_item)
            arrayAdapter.add(getString(R.string.every_day))
            arrayAdapter.add(getString(R.string.every_week))
            arrayAdapter.add(getString(R.string.every_month))
            builder.setAdapter(arrayAdapter) { dialog, which ->
                freqDen = when (which) {
                    1 -> 7
                    2 -> 30
                    else -> 1
                }
                populateFrequency()
                dialog.dismiss()
            }
            builder.show()
        }

        populateReminder()
        binding.reminderTimePicker.setOnClickListener { onReminderTimePickerClick() }

        binding.reminderDatePicker.setOnClickListener {
            val dialog = WeekdayPickerDialog()
            dialog.setListener { days: WeekdayList ->
                reminderDays = days
                if (reminderDays.isEmpty) reminderDays = WeekdayList.EVERY_DAY
                populateReminder()
            }
            dialog.setSelectedDays(reminderDays)
            dialog.dismissCurrentAndShow(supportFragmentManager, "dayPicker")
        }

        binding.buttonSave.setOnClickListener {
            if (validate()) save()
        }

        for (fragment in supportFragmentManager.fragments) {
            (fragment as DialogFragment).dismiss()
        }
    }

    private fun showScheduleTypePicker() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle(R.string.select_frequency_type)
        val items = arrayOf(
            getString(R.string.freq_type_simple),
            getString(R.string.freq_type_time_window),
            getString(R.string.freq_type_pattern)
        )
        builder.setItems(items) { _, which ->
            when (which) {
                HabitSchedule.TYPE_SIMPLE -> showSimpleFrequencyPicker()
                HabitSchedule.TYPE_TIME_WINDOW -> showTimeWindowPicker()
                HabitSchedule.TYPE_PATTERN -> showPatternPicker()
            }
        }
        builder.show()
    }

    private fun showSimpleFrequencyPicker() {
        val picker = FrequencyPickerDialog(freqNum, freqDen)
        picker.onFrequencyPicked = { num, den ->
            scheduleType = HabitSchedule.TYPE_SIMPLE
            freqNum = num
            freqDen = den
            populateFrequency()
            populateReminder()
        }
        picker.dismissCurrentAndShow(supportFragmentManager, "frequencyPicker")
    }

    private fun showTimeWindowPicker() {
        val picker = TimeWindowPickerDialog(
            freqWindowCount, freqWindowStartHour, freqWindowStartMin,
            freqWindowEndHour, freqWindowEndMin
        )
        picker.onSchedulePicked = { tw ->
            scheduleType = HabitSchedule.TYPE_TIME_WINDOW
            freqWindowCount = tw.count
            freqWindowStartHour = tw.startHour
            freqWindowStartMin = tw.startMin
            freqWindowEndHour = tw.endHour
            freqWindowEndMin = tw.endMin
            // If reminder was off, default to on for new schedule types
            if (reminderHour < 0) {
                reminderHour = -1  // keep "off" convention, user must enable
            }
            populateFrequency()
            populateReminder()
        }
        picker.dismissCurrentAndShow(supportFragmentManager, "timeWindowPicker")
    }

    private fun showPatternPicker() {
        val intent = Intent(this, PatternPickerActivity::class.java)
        intent.putExtra(PatternPickerActivity.EXTRA_SEG_NUMS, patternSegNums)
        intent.putExtra(PatternPickerActivity.EXTRA_SEG_DENS, patternSegDens)
        intent.putExtra(PatternPickerActivity.EXTRA_SEG_DURS, patternSegDurs)
        @Suppress("DEPRECATION")
        startActivityForResult(intent, PatternPickerActivity.REQUEST_CODE)
    }

    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PatternPickerActivity.REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            scheduleType = HabitSchedule.TYPE_PATTERN
            patternSegNums = data.getIntArrayExtra(PatternPickerActivity.EXTRA_SEG_NUMS) ?: intArrayOf(1)
            patternSegDens = data.getIntArrayExtra(PatternPickerActivity.EXTRA_SEG_DENS) ?: intArrayOf(1)
            patternSegDurs = data.getIntArrayExtra(PatternPickerActivity.EXTRA_SEG_DURS) ?: intArrayOf(7)
            populateFrequency()
            populateReminder()
        }
    }

    private fun onReminderTimePickerClick() {
        val currentHour = if (reminderHour >= 0) reminderHour else 8
        val currentMin = if (reminderMin >= 0) reminderMin else 0
        val is24HourMode = DateFormat.is24HourFormat(this)
        val dialog = TimePickerDialog.newInstance(
            object : TimePickerDialog.OnTimeSetListener {
                override fun onTimeSet(view: RadialPickerLayout?, hourOfDay: Int, minute: Int) {
                    reminderHour = hourOfDay
                    reminderMin = minute
                    populateReminder()
                }
                override fun onTimeCleared(view: RadialPickerLayout?) {
                    reminderHour = -1
                    reminderMin = -1
                    reminderDays = WeekdayList.EVERY_DAY
                    populateReminder()
                }
            },
            currentHour, currentMin, is24HourMode, androidColor
        )
        dialog.dismissCurrentAndShow(supportFragmentManager, "timePicker")
    }

    private fun save() {
        val component = (application as HabitsApplication).component
        val habit = component.modelFactory.buildHabit()

        var original: Habit? = null
        if (habitId >= 0) {
            original = component.habitList.getById(habitId)!!
            habit.copyFrom(original)
        }

        habit.name = binding.nameInput.text.trim().toString()
        habit.question = binding.questionInput.text.trim().toString()
        habit.description = binding.notesInput.text.trim().toString()
        habit.category = binding.categoryInput.text.trim().toString()
        habit.color = color

        when (scheduleType) {
            HabitSchedule.TYPE_TIME_WINDOW -> {
                val tw = HabitSchedule.TimeWindow(
                    freqWindowCount, freqWindowStartHour, freqWindowStartMin,
                    freqWindowEndHour, freqWindowEndMin
                )
                habit.schedule = tw
                habit.frequency = tw.toFrequency()
                habit.reminder = if (reminderHour == -2)
                    Reminder(-1, -1, reminderDays)
                else null
            }
            HabitSchedule.TYPE_PATTERN -> {
                val segs = patternSegNums.indices.map { i ->
                    HabitSchedule.Pattern.Segment(
                        freqNum = patternSegNums[i],
                        freqDen = patternSegDens[i],
                        durationDays = patternSegDurs[i]
                    )
                }
                val today = getToday()
                val pattern = HabitSchedule.Pattern(
                    segments = segs,
                    startDaysSince2000 = today.daysSince2000
                )
                habit.schedule = pattern
                habit.frequency = pattern.toFrequency()
                habit.reminder = if (reminderHour == -2)
                    Reminder(-1, -1, reminderDays)
                else null
            }
            else -> {
                habit.schedule = null
                habit.frequency = Frequency(freqNum, freqDen)
                habit.reminder = if (reminderHour >= 0)
                    Reminder(reminderHour, reminderMin, reminderDays)
                else null
            }
        }

        if (habitType == HabitType.NUMERICAL) {
            habit.targetValue = binding.targetInput.text.toString().toDouble()
            habit.targetType = targetType
            habit.unit = binding.unitInput.text.trim().toString()
        }
        habit.type = habitType

        val command = if (habitId >= 0) {
            EditHabitCommand(component.habitList, habitId, habit)
        } else {
            CreateHabitCommand(component.modelFactory, component.habitList, habit)
        }
        component.commandRunner.run(command)
        finish()
    }

    private fun validate(): Boolean {
        var isValid = true
        if (binding.nameInput.text.isEmpty()) {
            binding.nameInput.error = getFormattedValidationError(R.string.validation_cannot_be_blank)
            isValid = false
        }
        if (habitType == HabitType.NUMERICAL) {
            if (binding.targetInput.text.isEmpty()) {
                binding.targetInput.error = getString(R.string.validation_cannot_be_blank)
                isValid = false
            }
        }
        return isValid
    }

    private fun populateReminder() {
        when (scheduleType) {
            HabitSchedule.TYPE_SIMPLE -> {
                binding.reminderTimePicker.visibility = View.VISIBLE
                binding.reminderToggleRow.visibility = View.GONE
                if (reminderHour < 0) {
                    binding.reminderTimePicker.text = getString(R.string.reminder_off)
                    binding.reminderDatePicker.visibility = View.GONE
                    binding.reminderDivider.visibility = View.GONE
                } else {
                    val time = formatTime(this, reminderHour, reminderMin)
                    binding.reminderTimePicker.text = time
                    binding.reminderDatePicker.visibility = View.VISIBLE
                    binding.reminderDivider.visibility = View.VISIBLE
                    binding.reminderDatePicker.text = reminderDays.toFormattedString(this)
                }
            }
            else -> {
                binding.reminderTimePicker.visibility = View.GONE
                binding.reminderToggleRow.visibility = View.VISIBLE
                binding.reminderDatePicker.visibility = View.GONE
                binding.reminderDivider.visibility = View.GONE
                val isOn = (reminderHour == -2)
                binding.reminderToggle.setOnCheckedChangeListener(null)
                binding.reminderToggle.isChecked = isOn
                binding.reminderToggle.setOnCheckedChangeListener { _, checked ->
                    reminderHour = if (checked) -2 else -1
                }
            }
        }
    }

    @SuppressLint("StringFormatMatches")
    private fun populateFrequency() {
        when (scheduleType) {
            HabitSchedule.TYPE_TIME_WINDOW -> {
                val tw = HabitSchedule.TimeWindow(
                    freqWindowCount, freqWindowStartHour, freqWindowStartMin,
                    freqWindowEndHour, freqWindowEndMin
                )
                val start = formatTime(this, freqWindowStartHour, freqWindowStartMin) ?: "?"
                val end = formatTime(this, freqWindowEndHour, freqWindowEndMin) ?: "?"
                binding.booleanFrequencyPicker.text =
                    getString(R.string.x_times_between_hours, freqWindowCount, start, end)
            }
            HabitSchedule.TYPE_PATTERN -> {
                binding.booleanFrequencyPicker.text = getString(R.string.pattern_schedule)
            }
            else -> {
                binding.booleanFrequencyPicker.text = formatFrequency(freqNum, freqDen, resources)
            }
        }
        binding.numericalFrequencyPicker.text = when (freqDen) {
            1 -> getString(R.string.every_day)
            7 -> getString(R.string.every_week)
            30 -> getString(R.string.every_month)
            else -> "$freqNum/$freqDen"
        }
    }

    private fun populateTargetType() {
        binding.targetTypePicker.text = when (targetType) {
            NumericalHabitType.AT_MOST -> getString(R.string.target_type_at_most)
            else -> getString(R.string.target_type_at_least)
        }
    }

    private fun updateColors() {
        androidColor = themeSwitcher.currentTheme.color(color).toInt()
        binding.colorButton.backgroundTintList = ColorStateList.valueOf(androidColor)
        if (!themeSwitcher.isNightMode) {
            window.statusBarColor = androidColor
            binding.toolbar.setBackgroundColor(androidColor)
        }
    }

    private fun getFormattedValidationError(@StringRes resId: Int): Spanned {
        val html = "<font color=#FFFFFF>${getString(resId)}</font>"
        return Html.fromHtml(html)
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        with(state) {
            putLong("habitId", habitId)
            putInt("habitType", habitType.value)
            putInt("paletteColor", color.paletteIndex)
            putInt("androidColor", androidColor)
            putInt("freqNum", freqNum)
            putInt("freqDen", freqDen)
            putInt("reminderHour", reminderHour)
            putInt("reminderMin", reminderMin)
            putInt("reminderDays", reminderDays.toInteger())
            putInt("scheduleType", scheduleType)
            putInt("freqWindowCount", freqWindowCount)
            putInt("freqWindowStartHour", freqWindowStartHour)
            putInt("freqWindowStartMin", freqWindowStartMin)
            putInt("freqWindowEndHour", freqWindowEndHour)
            putInt("freqWindowEndMin", freqWindowEndMin)
            putIntArray("patternSegNums", patternSegNums)
            putIntArray("patternSegDens", patternSegDens)
            putIntArray("patternSegDurs", patternSegDurs)
        }
    }
}
