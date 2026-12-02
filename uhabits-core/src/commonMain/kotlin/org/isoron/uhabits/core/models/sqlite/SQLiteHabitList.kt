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
package org.isoron.uhabits.core.models.sqlite

import me.tatarka.inject.annotations.Inject
import org.isoron.platform.Synchronized
import org.isoron.uhabits.core.database.HabitData
import org.isoron.uhabits.core.database.HabitRepository
import org.isoron.uhabits.core.database.ScheduleSegmentData
import org.isoron.uhabits.core.database.ScheduleSegmentRepository
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.HabitMatcher
import org.isoron.uhabits.core.models.HabitSchedule
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.ModelFactory
import org.isoron.uhabits.core.models.NumericalHabitType
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.models.Reminder
import org.isoron.uhabits.core.models.WeekdayList
import org.isoron.uhabits.core.models.memory.MemoryHabitList

/**
 * Implementation of a [HabitList] that is backed by SQLite.
 */
@Inject
class SQLiteHabitList(private val modelFactory: ModelFactory) : HabitList() {
    private val repository: HabitRepository = (modelFactory as SQLModelFactory).habitRepository
    private val segmentRepository: ScheduleSegmentRepository = (modelFactory as SQLModelFactory).scheduleSegmentRepository
    private val list: MemoryHabitList = MemoryHabitList()
    private var loaded = false

    private fun loadRecords() {
        if (loaded) return
        loaded = true
        list.removeAll()
        val records = repository.findAll()
        var shouldRebuildOrder = false
        for ((expectedPosition, rec) in records.withIndex()) {
            if (rec.position != expectedPosition) shouldRebuildOrder = true
            val h = modelFactory.buildHabit()
            copyTo(rec, h)
            if (rec.freqType == HabitSchedule.TYPE_PATTERN && h.id != null) {
                val segData = segmentRepository.findByHabitId(h.id!!)
                h.schedule = HabitSchedule.Pattern(
                    segments = segData.map {
                        HabitSchedule.Pattern.Segment(it.freqNum, it.freqDen, it.durationDays)
                    },
                    startDaysSince2000 = rec.freqPatternStart
                )
            }
            (h.originalEntries as SQLiteEntryList).habitId = h.id
            list.add(h)
        }
        if (shouldRebuildOrder) rebuildOrder()
    }

    @Synchronized
    override fun add(habit: Habit) {
        loadRecords()
        require(list.indexOf(habit) < 0) { "habit already added" }
        habit.position = size()
        val data = copyFrom(habit)
        val id = repository.insert(data)
        habit.id = id
        (habit.originalEntries as SQLiteEntryList).habitId = id
        saveSegments(habit)
        list.add(habit)
        observable.notifyListeners()
    }

    private fun saveSegments(habit: Habit) {
        val id = habit.id ?: return
        val pattern = habit.schedule as? HabitSchedule.Pattern ?: return
        segmentRepository.replaceForHabit(
            id,
            pattern.segments.mapIndexed { i, seg ->
                ScheduleSegmentData(id, i, seg.freqNum, seg.freqDen, seg.durationDays, false)
            }
        )
    }

    @Synchronized
    override fun getById(id: Long): Habit? {
        loadRecords()
        return list.getById(id)
    }

    @Synchronized
    override fun getByUUID(uuid: String?): Habit? {
        loadRecords()
        return list.getByUUID(uuid)
    }

    @Synchronized
    override fun getByPosition(position: Int): Habit {
        loadRecords()
        return list.getByPosition(position)
    }

    @Synchronized
    override fun getFiltered(matcher: HabitMatcher?): HabitList {
        loadRecords()
        return list.getFiltered(matcher)
    }

    @set:Synchronized
    override var primaryOrder: Order
        get() = list.primaryOrder
        set(order) {
            list.primaryOrder = order
            observable.notifyListeners()
        }

    @set:Synchronized
    override var secondaryOrder: Order
        get() = list.secondaryOrder
        set(order) {
            list.secondaryOrder = order
            observable.notifyListeners()
        }

    @Synchronized
    override fun indexOf(h: Habit): Int {
        loadRecords()
        return list.indexOf(h)
    }

    @Synchronized
    override fun iterator(): Iterator<Habit> {
        loadRecords()
        return list.iterator()
    }

    @Synchronized
    private fun rebuildOrder() {
        val records = repository.findAll()
        for ((pos, r) in records.withIndex()) {
            if (r.position != pos) {
                r.position = pos
                repository.update(r)
            }
        }
    }

    @Synchronized
    override fun remove(h: Habit) {
        loadRecords()
        list.remove(h)
        h.originalEntries.clear()
        h.id?.let { segmentRepository.replaceForHabit(it, emptyList()) }
        repository.delete(h.id!!)
        rebuildOrder()
        observable.notifyListeners()
    }

    @Synchronized
    override fun removeAll() {
        list.removeAll()
        repository.execSQL("delete from habits")
        repository.execSQL("delete from repetitions")
        repository.execSQL("delete from HabitScheduleSegments")
        observable.notifyListeners()
    }

    @Synchronized
    override fun reorder(from: Habit, to: Habit) {
        loadRecords()
        val fromPos = from.position
        val toPos = to.position
        list.reorder(from, to)
        if (toPos < fromPos) {
            repository.execSQL(
                "update habits set position = position + 1 " +
                    "where position >= $toPos and position < $fromPos"
            )
        } else {
            repository.execSQL(
                "update habits set position = position - 1 " +
                    "where position > $fromPos and position <= $toPos"
            )
        }
        val data = copyFrom(from)
        data.position = toPos
        repository.update(data)
        observable.notifyListeners()
    }

    @Synchronized
    override fun moveBefore(habit: Habit, ref: Habit) {
        move(habit, ref, before = true)
    }

    @Synchronized
    override fun moveAfter(habit: Habit, ref: Habit) {
        move(habit, ref, before = false)
    }

    private fun move(habit: Habit, ref: Habit, before: Boolean) {
        loadRecords()
        check(primaryOrder == Order.BY_POSITION) { "cannot move habit in a list that is not in BY_POSITION order" }
        require(list.indexOf(habit) >= 0) { "list does not contain habit" }
        require(list.indexOf(ref) >= 0) { "list does not contain reference habit" }
        require(habit != ref) { "habit and reference habit must differ" }
        val fromPos = habit.position
        if (before) list.moveBefore(habit, ref) else list.moveAfter(habit, ref)
        val toPos = habit.position
        if (toPos < fromPos) {
            repository.execSQL(
                "update habits set position = position + 1 " +
                    "where position >= $toPos and position < $fromPos"
            )
        } else if (toPos > fromPos) {
            repository.execSQL(
                "update habits set position = position - 1 " +
                    "where position > $fromPos and position <= $toPos"
            )
        }
        val data = copyFrom(habit)
        data.position = toPos
        repository.update(data)
        observable.notifyListeners()
    }

    @Synchronized
    override fun repair() {
        loadRecords()
        rebuildOrder()
        observable.notifyListeners()
    }

    @Synchronized
    override fun size(): Int {
        loadRecords()
        return list.size()
    }

    @Synchronized
    override fun update(habits: List<Habit>) {
        loadRecords()
        list.update(habits)
        for (h in habits) {
            val data = copyFrom(h)
            repository.update(data)
            saveSegments(h)
        }
        observable.notifyListeners()
    }

    override fun resort() {
        list.resort()
        observable.notifyListeners()
    }

    @Synchronized
    fun reload() {
        loaded = false
    }

    companion object {
        fun copyFrom(habit: Habit): HabitData {
            val schedule = habit.schedule
            val (numerator, denominator) = when (schedule) {
                is HabitSchedule.TimeWindow -> Pair(schedule.count.coerceAtLeast(1), 1)
                is HabitSchedule.Pattern -> schedule.toFrequency().let { Pair(it.numerator, it.denominator) }
                null -> Pair(habit.frequency.numerator, habit.frequency.denominator)
            }
            val freqType = when (schedule) {
                is HabitSchedule.TimeWindow -> HabitSchedule.TYPE_TIME_WINDOW
                is HabitSchedule.Pattern -> HabitSchedule.TYPE_PATTERN
                null -> HabitSchedule.TYPE_SIMPLE
            }
            return HabitData(
                id = habit.id,
                name = habit.name,
                description = habit.description,
                question = habit.question,
                freqNum = numerator,
                freqDen = denominator,
                color = habit.color.paletteIndex,
                position = habit.position,
                reminderHour = habit.reminder?.hour?.takeIf { it >= 0 },
                reminderMin = habit.reminder?.minute?.takeIf { it >= 0 },
                reminderDays = habit.reminder?.days?.toInteger() ?: 0,
                highlight = 0,
                archived = if (habit.isArchived) 1 else 0,
                type = habit.type.value,
                targetValue = habit.targetValue,
                targetType = habit.targetType.value,
                unit = habit.unit,
                uuid = habit.uuid,
                category = habit.category,
                freqType = freqType,
                freqWindowCount = (schedule as? HabitSchedule.TimeWindow)?.count,
                freqWindowStartHour = (schedule as? HabitSchedule.TimeWindow)?.startHour,
                freqWindowStartMin = (schedule as? HabitSchedule.TimeWindow)?.startMin,
                freqWindowEndHour = (schedule as? HabitSchedule.TimeWindow)?.endHour,
                freqWindowEndMin = (schedule as? HabitSchedule.TimeWindow)?.endMin,
                freqPatternStart = (schedule as? HabitSchedule.Pattern)?.startDaysSince2000 ?: 0,
                freqPatternReminderHour = 9,
                freqPatternReminderMin = 0
            )
        }

        fun copyTo(data: HabitData, habit: Habit) {
            habit.id = data.id
            habit.name = data.name
            habit.description = data.description
            habit.question = data.question
            habit.color = PaletteColor(data.color)
            habit.isArchived = data.archived != 0
            habit.type = HabitType.fromInt(data.type)
            habit.targetType = NumericalHabitType.fromInt(data.targetType)
            habit.targetValue = data.targetValue
            habit.unit = data.unit
            habit.position = data.position
            habit.uuid = data.uuid
            habit.category = data.category

            when (data.freqType) {
                HabitSchedule.TYPE_TIME_WINDOW -> {
                    val count = data.freqWindowCount ?: 1
                    val tw = HabitSchedule.TimeWindow(
                        count = count,
                        startHour = data.freqWindowStartHour ?: 9,
                        startMin = data.freqWindowStartMin ?: 0,
                        endHour = data.freqWindowEndHour ?: 21,
                        endMin = data.freqWindowEndMin ?: 0
                    )
                    habit.schedule = tw
                    habit.frequency = tw.toFrequency()
                }
                HabitSchedule.TYPE_PATTERN -> {
                    // Segments loaded separately after copyTo; set placeholder here
                    habit.frequency = Frequency(data.freqNum, data.freqDen)
                    // Pattern schedule assigned in loadRecords after segment query
                }
                else -> {
                    habit.schedule = null
                    habit.frequency = Frequency(data.freqNum, data.freqDen)
                }
            }

            // Reminder: hour=-1 means "enabled, time from schedule"
            if (data.reminderHour != null && data.reminderMin != null) {
                habit.reminder = Reminder(data.reminderHour!!, data.reminderMin!!, WeekdayList(data.reminderDays))
            } else if (data.freqType != HabitSchedule.TYPE_SIMPLE && data.reminderDays != 0) {
                // Non-simple schedule with day filter but no explicit time
                habit.reminder = Reminder(-1, -1, WeekdayList(data.reminderDays))
            }
        }
    }
}
