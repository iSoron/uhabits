package org.isoron.uhabits.core.database

import org.isoron.platform.io.Database
import org.isoron.platform.io.StepResult

data class ScheduleSegmentData(
    val habitId: Long,
    val position: Int,
    val freqNum: Int,
    val freqDen: Int,
    val durationDays: Int,
    val stop: Boolean
)

class ScheduleSegmentRepository(private val db: Database) {

    private val findByHabitStmt by lazy {
        db.prepareStatement(
            "SELECT habit_id, position, freq_num, freq_den, duration_days, stop " +
            "FROM HabitScheduleSegments WHERE habit_id = ? ORDER BY position"
        )
    }

    private val deleteByHabitStmt by lazy {
        db.prepareStatement("DELETE FROM HabitScheduleSegments WHERE habit_id = ?")
    }

    private val insertStmt by lazy {
        db.prepareStatement(
            "INSERT INTO HabitScheduleSegments(habit_id, position, freq_num, freq_den, duration_days, stop) " +
            "VALUES (?, ?, ?, ?, ?, ?)"
        )
    }

    fun findByHabitId(habitId: Long): List<ScheduleSegmentData> {
        findByHabitStmt.reset()
        findByHabitStmt.bindLong(1, habitId)
        val results = mutableListOf<ScheduleSegmentData>()
        while (findByHabitStmt.step() == StepResult.ROW) {
            results.add(
                ScheduleSegmentData(
                    habitId = findByHabitStmt.getLong(0),
                    position = findByHabitStmt.getInt(1),
                    freqNum = findByHabitStmt.getInt(2),
                    freqDen = findByHabitStmt.getInt(3),
                    durationDays = findByHabitStmt.getInt(4),
                    stop = findByHabitStmt.getInt(5) != 0
                )
            )
        }
        return results
    }

    fun replaceForHabit(habitId: Long, segments: List<ScheduleSegmentData>) {
        deleteByHabitStmt.reset()
        deleteByHabitStmt.bindLong(1, habitId)
        deleteByHabitStmt.step()

        for ((index, seg) in segments.withIndex()) {
            insertStmt.reset()
            insertStmt.bindLong(1, habitId)
            insertStmt.bindInt(2, index)
            insertStmt.bindInt(3, seg.freqNum)
            insertStmt.bindInt(4, seg.freqDen)
            insertStmt.bindInt(5, seg.durationDays)
            insertStmt.bindInt(6, if (seg.stop) 1 else 0)
            insertStmt.step()
        }
    }
}
