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
package org.isoron.uhabits.core.models

/**
 * Describes how a habit should be scheduled for reminders.
 *
 * [TimeWindow]: fire [count] notifications evenly spread between [startHour]:[startMin]
 *   and [endHour]:[endMin] each day. The equivalent [Frequency] for scoring is Frequency(count, 1).
 *
 * [Pattern]: a sequence of phases, each with its own frequency and duration.
 *   Reminders fire at [reminderHour]:[reminderMin] on each "due" day.
 *   The equivalent [Frequency] for scoring is computed from the current active segment.
 */
sealed class HabitSchedule {

    data class TimeWindow(
        val count: Int,
        val startHour: Int,
        val startMin: Int,
        val endHour: Int,
        val endMin: Int
    ) : HabitSchedule() {
        /** Minutes between successive occurrences (0 when count <= 1). */
        val intervalMinutes: Int
            get() {
                val totalMins = endHour * 60 + endMin - (startHour * 60 + startMin)
                return if (count <= 1 || totalMins <= 0) 0 else totalMins / (count - 1)
            }

        /** Equivalent simple frequency for scoring purposes. */
        fun toFrequency(): Frequency = Frequency(count.coerceAtLeast(1), 1)
    }

    data class Pattern(
        val segments: List<Segment>,
        /** Days since 2000-01-01, same epoch as [org.isoron.platform.time.LocalDate]. */
        val startDaysSince2000: Int = 0
    ) : HabitSchedule() {

        data class Segment(
            val freqNum: Int,
            val freqDen: Int,
            /** Number of days this segment lasts. 0 means "rest of the pattern / forever". */
            val durationDays: Int
        )

        /** Returns the segment that is active [dayOffset] days after [startDaysSince2000]. */
        fun segmentAt(dayOffset: Int): Segment? {
            var remaining = dayOffset
            for (segment in segments) {
                if (segment.durationDays == 0 || remaining < segment.durationDays) return segment
                remaining -= segment.durationDays
            }
            return null
        }

        /** Equivalent simple frequency for the given day (days since 2000). */
        fun frequencyAt(daysSince2000: Int): Frequency? {
            val offset = daysSince2000 - startDaysSince2000
            if (offset < 0) return null
            val seg = segmentAt(offset) ?: return null
            return Frequency(seg.freqNum, seg.freqDen)
        }

        /** Best-effort single frequency for scoring (uses first segment). */
        fun toFrequency(): Frequency =
            segments.firstOrNull()?.let { Frequency(it.freqNum, it.freqDen) } ?: Frequency.DAILY
    }

    companion object {
        const val TYPE_SIMPLE = 0
        const val TYPE_TIME_WINDOW = 1
        const val TYPE_PATTERN = 2
    }
}
