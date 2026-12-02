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

import org.isoron.platform.io.csvLine
import org.isoron.platform.io.format

/**
 * An ordered collection of [Habit]s.
 */
abstract class HabitList : Iterable<Habit> {
    open val observable: ModelObservable = ModelObservable()

    open var filter: HabitMatcher = HabitMatcher(isArchivedAllowed = true)
        internal set

    /**
     * Creates a new HabitList.
     *
     * Depending on the implementation, this list can either be empty or be
     * populated by some pre-existing habits, for example, from a certain
     * database.
     */
    constructor()

    protected constructor(filter: HabitMatcher) {
        this.filter = filter
    }

    /**
     * Inserts a new habit in the list.
     *
     * If the id of the habit is null, the list will assign it a new id, which
     * is guaranteed to be unique in the scope of the list. If id is not null,
     * the caller should make sure that the list does not already contain
     * another habit with same id, otherwise a RuntimeException will be thrown.
     *
     * @param habit the habit to be inserted
     * @throws IllegalArgumentException if the habit is already on the list.
     */
    @Throws(IllegalArgumentException::class)
    abstract fun add(habit: Habit)

    /**
     * Returns the habit with specified id.
     *
     * @param id the id of the habit
     * @return the habit, or null if none exist
     */
    abstract fun getById(id: Long): Habit?

    /**
     * Returns the habit with specified UUID.
     *
     * @param uuid the UUID of the habit
     * @return the habit, or null if none exist
     */
    abstract fun getByUUID(uuid: String?): Habit?

    /**
     * Returns the habit that occupies a certain position.
     *
     * @param position the position of the desired habit
     * @return the habit at that position
     * @throws IndexOutOfBoundsException when the position is invalid
     */
    abstract fun getByPosition(position: Int): Habit

    /**
     * Returns the list of habits that match a given condition.
     *
     * @param matcher the matcher that checks the condition
     * @return the list of matching habits
     */
    abstract fun getFiltered(matcher: HabitMatcher?): HabitList
    abstract var primaryOrder: Order
    abstract var secondaryOrder: Order

    /**
     * Returns the index of the given habit in the list, or -1 if the list does
     * not contain the habit.
     *
     * @param h the habit
     * @return the index of the habit, or -1 if not in the list
     */
    abstract fun indexOf(h: Habit): Int
    open val isEmpty: Boolean
        get() = size() == 0

    /**
     * Removes the given habit from the list.
     *
     * If the given habit is not in the list, does nothing.
     *
     * @param h the habit to be removed.
     */
    abstract fun remove(h: Habit)

    /**
     * Removes all the habits from the list.
     */
    open fun removeAll() {
        val copy = toList()
        for (h in copy) remove(h)
        observable.notifyListeners()
    }

    /**
     * Changes the position of a habit in the list.
     *
     * @param from the habit that should be moved
     * @param to   the habit that currently occupies the desired position
     */
    abstract fun reorder(from: Habit, to: Habit)

    open fun moveBefore(habit: Habit, ref: Habit) {
        throw UnsupportedOperationException("moveBefore is not supported by this HabitList")
    }

    open fun moveAfter(habit: Habit, ref: Habit) {
        throw UnsupportedOperationException("moveAfter is not supported by this HabitList")
    }

    open fun repair() {}

    /**
     * Returns the number of habits in this list.
     *
     * @return number of habits
     */
    abstract fun size(): Int

    /**
     * Notifies the list that a certain list of habits has been modified.
     *
     * Depending on the implementation, this operation might trigger a write to
     * disk, or do nothing at all. To make sure that the habits get persisted,
     * this operation must be called.
     *
     * @param habits the list of habits that have been modified.
     */
    abstract fun update(habits: List<Habit>)

    /**
     * Notifies the list that a certain habit has been modified.
     *
     * See [.update] for more details.
     *
     * @param habit the habit that has been modified.
     */
    open fun update(habit: Habit) {
        update(listOf(habit))
    }

    /**
     * Returns the list of habits in CSV format. There is one line for each
     * habit, containing the fields name, description, frequency numerator,
     * frequency denominator and color.
     */
    open fun writeCSV(): String {
        val sb = StringBuilder()
        val header = arrayOf(
            "Position",
            "Name",
            "Type",
            "Question",
            "Description",
            "FrequencyNumerator",
            "FrequencyDenominator",
            "Color",
            "Unit",
            "Target Type",
            "Target Value",
            "Archived?",
            "Category",
            "FreqType",
            "FreqWindowCount",
            "FreqWindowStartTime",
            "FreqWindowEndTime",
            "FreqPatternSegments"
        )
        sb.append(csvLine(header))
        for (habit in this) {
            val (numerator, denominator) = habit.frequency
            val schedule = habit.schedule
            val freqType = when (schedule) {
                is HabitSchedule.TimeWindow -> "TIME_WINDOW"
                is HabitSchedule.Pattern -> "PATTERN"
                null -> "SIMPLE"
            }
            val windowCount = (schedule as? HabitSchedule.TimeWindow)?.count?.toString() ?: ""
            val windowStart = (schedule as? HabitSchedule.TimeWindow)?.let {
                format("%02d", it.startHour) + ":" + format("%02d", it.startMin)
            } ?: ""
            val windowEnd = (schedule as? HabitSchedule.TimeWindow)?.let {
                format("%02d", it.endHour) + ":" + format("%02d", it.endMin)
            } ?: ""
            val patternSegs = (schedule as? HabitSchedule.Pattern)?.segments?.joinToString("|") {
                "${it.freqNum}/${it.freqDen}/${it.durationDays}"
            } ?: ""
            val cols = arrayOf(
                format("%03d", indexOf(habit) + 1),
                habit.name,
                habit.type.name,
                habit.question,
                habit.description,
                numerator.toString(),
                denominator.toString(),
                habit.color.toCsvColor(),
                if (habit.isNumerical) habit.unit else "",
                if (habit.isNumerical) habit.targetType.name else "",
                if (habit.isNumerical) format("%.1f", habit.targetValue) else "",
                habit.isArchived.toString(),
                habit.category,
                freqType,
                windowCount,
                windowStart,
                windowEnd,
                patternSegs
            )
            sb.append(csvLine(cols))
        }
        return sb.toString()
    }

    abstract fun resort()
    enum class Order {
        BY_NAME_ASC,
        BY_NAME_DESC,
        BY_COLOR_ASC,
        BY_COLOR_DESC,
        BY_SCORE_ASC,
        BY_SCORE_DESC,
        BY_STATUS_ASC,
        BY_STATUS_DESC,
        BY_POSITION
    }
}
