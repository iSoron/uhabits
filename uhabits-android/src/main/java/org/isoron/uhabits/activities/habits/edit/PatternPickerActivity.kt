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

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.isoron.uhabits.R
import org.isoron.uhabits.core.models.HabitSchedule
import org.isoron.uhabits.databinding.ActivityPatternPickerBinding
import org.isoron.uhabits.utils.applyRootViewInsets
import org.isoron.uhabits.utils.applyToolbarInsets

class PatternPickerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPatternPickerBinding

    // Spinner positions: 0=day(1), 1=week(7), 2=month(30)
    private val periodBaseUnits = intArrayOf(1, 7, 30)

    private data class SegmentState(
        var freqNum: Int,
        var freqDen: Int,
        var durationDays: Int
    )

    private val segments = mutableListOf<SegmentState>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPatternPickerBinding.inflate(layoutInflater)
        binding.root.applyRootViewInsets()
        binding.toolbar.applyToolbarInsets()
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        if (savedInstanceState != null) {
            val n = savedInstanceState.getInt("segmentCount", 0)
            repeat(n) { i ->
                segments.add(
                    SegmentState(
                        freqNum = savedInstanceState.getInt("seg_${i}_num"),
                        freqDen = savedInstanceState.getInt("seg_${i}_den"),
                        durationDays = savedInstanceState.getInt("seg_${i}_dur")
                    )
                )
            }
        } else {
            val segNums = intent.getIntArrayExtra(EXTRA_SEG_NUMS) ?: intArrayOf()
            val segDens = intent.getIntArrayExtra(EXTRA_SEG_DENS) ?: intArrayOf()
            val segDurs = intent.getIntArrayExtra(EXTRA_SEG_DURS) ?: intArrayOf()
            for (i in segNums.indices) {
                segments.add(SegmentState(
                    freqNum = segNums.getOrElse(i) { 1 },
                    freqDen = segDens.getOrElse(i) { 1 },
                    durationDays = segDurs.getOrElse(i) { 7 }
                ))
            }
            if (segments.isEmpty()) segments.add(SegmentState(1, 1, 7))
        }

        binding.addSegmentButton.setOnClickListener {
            syncAllFromViews()
            segments.add(SegmentState(1, 1, 7))
            rebuildSegmentViews()
        }
        binding.buttonSave.setOnClickListener { saveAndReturn() }

        rebuildSegmentViews()
    }

    // Returns (spinnerIndex, periodCount) for a given denominator
    private fun splitDenominator(den: Int): Pair<Int, Int> = when {
        den % 30 == 0 -> Pair(2, den / 30)
        den % 7 == 0  -> Pair(1, den / 7)
        else          -> Pair(0, den)  // days
    }

    private fun rebuildSegmentViews() {
        binding.segmentsContainer.removeAllViews()
        segments.forEachIndexed { i, seg ->
            val view = LayoutInflater.from(this).inflate(
                R.layout.item_schedule_segment, binding.segmentsContainer, false
            )

            view.findViewById<TextView>(R.id.segmentHeader).text =
                getString(R.string.segment_header, i + 1)

            val numInput = view.findViewById<EditText>(R.id.freqNumInput)
            val periodCountInput = view.findViewById<EditText>(R.id.periodCountInput)
            val spinner = view.findViewById<Spinner>(R.id.periodSpinner)
            val durInput = view.findViewById<EditText>(R.id.durationInput)

            numInput.setText(seg.freqNum.toString())
            durInput.setText(seg.durationDays.toString())

            val (spinnerIdx, periodCount) = splitDenominator(seg.freqDen)
            periodCountInput.setText(periodCount.toString())

            val periodLabels = arrayOf(
                getString(R.string.period_day),
                getString(R.string.period_week),
                getString(R.string.period_month)
            )
            val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, periodLabels)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            spinner.adapter = adapter
            spinner.setSelection(spinnerIdx)

            view.findViewById<View>(R.id.removeButton).setOnClickListener {
                syncAllFromViews()
                segments.removeAt(i)
                rebuildSegmentViews()
            }

            binding.segmentsContainer.addView(view)
        }
    }

    private fun syncAllFromViews() {
        val container = binding.segmentsContainer
        for (i in 0 until container.childCount) {
            if (i >= segments.size) break
            val view = container.getChildAt(i)
            val num = view.findViewById<EditText>(R.id.freqNumInput).text.toString().toIntOrNull() ?: 1
            val periodCount = view.findViewById<EditText>(R.id.periodCountInput).text.toString().toIntOrNull() ?: 1
            val spinner = view.findViewById<Spinner>(R.id.periodSpinner)
            val baseUnit = periodBaseUnits.getOrElse(spinner.selectedItemPosition) { 1 }
            val den = (baseUnit * periodCount.coerceAtLeast(1)).coerceAtLeast(1)
            val dur = view.findViewById<EditText>(R.id.durationInput).text.toString().toIntOrNull() ?: 0
            segments[i] = SegmentState(
                freqNum = num.coerceAtLeast(1),
                freqDen = den,
                durationDays = dur.coerceAtLeast(0)
            )
        }
    }

    private fun saveAndReturn() {
        syncAllFromViews()
        if (segments.isEmpty()) return

        val resultIntent = Intent()
        resultIntent.putExtra(EXTRA_SEG_NUMS, segments.map { it.freqNum }.toIntArray())
        resultIntent.putExtra(EXTRA_SEG_DENS, segments.map { it.freqDen }.toIntArray())
        resultIntent.putExtra(EXTRA_SEG_DURS, segments.map { it.durationDays }.toIntArray())
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        syncAllFromViews()
        state.putInt("segmentCount", segments.size)
        segments.forEachIndexed { i, seg ->
            state.putInt("seg_${i}_num", seg.freqNum)
            state.putInt("seg_${i}_den", seg.freqDen)
            state.putInt("seg_${i}_dur", seg.durationDays)
        }
    }

    companion object {
        const val EXTRA_SEG_NUMS = "patternSegNums"
        const val EXTRA_SEG_DENS = "patternSegDens"
        const val EXTRA_SEG_DURS = "patternSegDurs"
        const val REQUEST_CODE = 1002

        fun buildPattern(data: Intent): HabitSchedule.Pattern {
            val nums = data.getIntArrayExtra(EXTRA_SEG_NUMS) ?: intArrayOf()
            val dens = data.getIntArrayExtra(EXTRA_SEG_DENS) ?: intArrayOf()
            val durs = data.getIntArrayExtra(EXTRA_SEG_DURS) ?: intArrayOf()
            val segs = nums.indices.map { i ->
                HabitSchedule.Pattern.Segment(
                    freqNum = nums[i],
                    freqDen = dens[i],
                    durationDays = durs[i]
                )
            }
            return HabitSchedule.Pattern(segments = segs)
        }
    }
}
