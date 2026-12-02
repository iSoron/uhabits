package org.isoron.uhabits.core.database

import org.isoron.platform.io.Database
import org.isoron.platform.io.PreparedStatement
import org.isoron.platform.io.StepResult
import org.isoron.platform.io.queryLong
import org.isoron.platform.io.run

data class HabitData(
    var id: Long? = null,
    var name: String = "",
    var description: String = "",
    var question: String = "",
    var freqNum: Int = 1,
    var freqDen: Int = 1,
    var color: Int = 0,
    var position: Int = 0,
    var reminderHour: Int? = null,
    var reminderMin: Int? = null,
    var reminderDays: Int = 0,
    var highlight: Int = 0,
    var archived: Int = 0,
    var type: Int = 0,
    var targetValue: Double = 0.0,
    var targetType: Int = 0,
    var unit: String = "",
    var uuid: String? = null,
    var category: String = "",
    // Extended schedule fields (migration 27)
    var freqType: Int = 0,
    var freqWindowCount: Int? = null,
    var freqWindowStartHour: Int? = null,
    var freqWindowStartMin: Int? = null,
    var freqWindowEndHour: Int? = null,
    var freqWindowEndMin: Int? = null,
    var freqPatternStart: Int = 0,
    var freqPatternReminderHour: Int = 9,
    var freqPatternReminderMin: Int = 0
)

class HabitRepository(private val db: Database) {
    private val findAllStmt by lazy {
        db.prepareStatement(
            """SELECT id, name, description, question, freq_num, freq_den, color,
               position, reminder_hour, reminder_min, reminder_days, highlight,
               archived, type, target_value, target_type, unit, uuid, category,
               freq_type, freq_window_count, freq_window_start_hour, freq_window_start_min,
               freq_window_end_hour, freq_window_end_min, freq_pattern_start,
               freq_pattern_reminder_hour, freq_pattern_reminder_min
               FROM Habits ORDER BY position"""
        )
    }

    private val insertStmt by lazy {
        db.prepareStatement(
            """INSERT INTO Habits(name, description, question, freq_num, freq_den,
               color, position, reminder_hour, reminder_min, reminder_days,
               highlight, archived, type, target_value, target_type, unit, uuid, category,
               freq_type, freq_window_count, freq_window_start_hour, freq_window_start_min,
               freq_window_end_hour, freq_window_end_min, freq_pattern_start,
               freq_pattern_reminder_hour, freq_pattern_reminder_min)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"""
        )
    }

    private val insertWithIdStmt by lazy {
        db.prepareStatement(
            """INSERT INTO Habits(id, name, description, question, freq_num, freq_den,
               color, position, reminder_hour, reminder_min, reminder_days,
               highlight, archived, type, target_value, target_type, unit, uuid, category,
               freq_type, freq_window_count, freq_window_start_hour, freq_window_start_min,
               freq_window_end_hour, freq_window_end_min, freq_pattern_start,
               freq_pattern_reminder_hour, freq_pattern_reminder_min)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"""
        )
    }

    private val updateStmt by lazy {
        db.prepareStatement(
            """UPDATE Habits SET name=?, description=?, question=?, freq_num=?,
               freq_den=?, color=?, position=?, reminder_hour=?, reminder_min=?,
               reminder_days=?, highlight=?, archived=?, type=?, target_value=?,
               target_type=?, unit=?, uuid=?, category=?,
               freq_type=?, freq_window_count=?, freq_window_start_hour=?,
               freq_window_start_min=?, freq_window_end_hour=?, freq_window_end_min=?,
               freq_pattern_start=?, freq_pattern_reminder_hour=?,
               freq_pattern_reminder_min=? WHERE id=?"""
        )
    }

    private val deleteStmt by lazy {
        db.prepareStatement("DELETE FROM Habits WHERE id = ?")
    }

    fun findAll(): List<HabitData> {
        findAllStmt.reset()
        val results = mutableListOf<HabitData>()
        while (findAllStmt.step() == StepResult.ROW) {
            results.add(readRow(findAllStmt))
        }
        return results
    }

    fun insert(data: HabitData): Long {
        if (data.id != null) {
            insertWithIdStmt.reset()
            insertWithIdStmt.bindLong(1, data.id!!)
            bindForInsert(insertWithIdStmt, data, offset = 1)
            insertWithIdStmt.step()
            return data.id!!
        }
        insertStmt.reset()
        bindForInsert(insertStmt, data)
        insertStmt.step()
        return db.queryLong("SELECT last_insert_rowid()")
    }

    fun update(data: HabitData) {
        updateStmt.reset()
        bindForInsert(updateStmt, data)
        updateStmt.bindLong(28, data.id!!)
        updateStmt.step()
    }

    fun delete(id: Long) {
        deleteStmt.reset()
        deleteStmt.bindLong(1, id)
        deleteStmt.step()
    }

    fun execSQL(sql: String) = db.run(sql)

    fun execSQL(sql: String, bind: PreparedStatement.() -> Unit) = db.run(sql, bind)

    private fun bindForInsert(stmt: PreparedStatement, data: HabitData, offset: Int = 0) {
        val o = offset
        stmt.bindText(1 + o, data.name)
        stmt.bindText(2 + o, data.description)
        stmt.bindText(3 + o, data.question)
        stmt.bindInt(4 + o, data.freqNum)
        stmt.bindInt(5 + o, data.freqDen)
        stmt.bindInt(6 + o, data.color)
        stmt.bindInt(7 + o, data.position)
        if (data.reminderHour != null) stmt.bindInt(8 + o, data.reminderHour!!) else stmt.bindNull(8 + o)
        if (data.reminderMin != null) stmt.bindInt(9 + o, data.reminderMin!!) else stmt.bindNull(9 + o)
        stmt.bindInt(10 + o, data.reminderDays)
        stmt.bindInt(11 + o, data.highlight)
        stmt.bindInt(12 + o, data.archived)
        stmt.bindInt(13 + o, data.type)
        stmt.bindReal(14 + o, data.targetValue)
        stmt.bindInt(15 + o, data.targetType)
        stmt.bindText(16 + o, data.unit)
        if (data.uuid != null) stmt.bindText(17 + o, data.uuid!!) else stmt.bindNull(17 + o)
        stmt.bindText(18 + o, data.category)
        stmt.bindInt(19 + o, data.freqType)
        if (data.freqWindowCount != null) stmt.bindInt(20 + o, data.freqWindowCount!!) else stmt.bindNull(20 + o)
        if (data.freqWindowStartHour != null) stmt.bindInt(21 + o, data.freqWindowStartHour!!) else stmt.bindNull(21 + o)
        if (data.freqWindowStartMin != null) stmt.bindInt(22 + o, data.freqWindowStartMin!!) else stmt.bindNull(22 + o)
        if (data.freqWindowEndHour != null) stmt.bindInt(23 + o, data.freqWindowEndHour!!) else stmt.bindNull(23 + o)
        if (data.freqWindowEndMin != null) stmt.bindInt(24 + o, data.freqWindowEndMin!!) else stmt.bindNull(24 + o)
        stmt.bindInt(25 + o, data.freqPatternStart)
        stmt.bindInt(26 + o, data.freqPatternReminderHour)
        stmt.bindInt(27 + o, data.freqPatternReminderMin)
    }

    private fun readRow(stmt: PreparedStatement): HabitData {
        return HabitData(
            id = stmt.getLong(0),
            name = stmt.getText(1),
            description = stmt.getText(2),
            question = stmt.getText(3),
            freqNum = stmt.getInt(4),
            freqDen = stmt.getInt(5),
            color = stmt.getInt(6),
            position = stmt.getInt(7),
            reminderHour = stmt.getIntOrNull(8),
            reminderMin = stmt.getIntOrNull(9),
            reminderDays = stmt.getInt(10),
            highlight = stmt.getInt(11),
            archived = stmt.getInt(12),
            type = stmt.getInt(13),
            targetValue = stmt.getReal(14),
            targetType = stmt.getInt(15),
            unit = stmt.getText(16),
            uuid = stmt.getTextOrNull(17),
            category = stmt.getText(18),
            freqType = stmt.getInt(19),
            freqWindowCount = stmt.getIntOrNull(20),
            freqWindowStartHour = stmt.getIntOrNull(21),
            freqWindowStartMin = stmt.getIntOrNull(22),
            freqWindowEndHour = stmt.getIntOrNull(23),
            freqWindowEndMin = stmt.getIntOrNull(24),
            freqPatternStart = stmt.getInt(25),
            freqPatternReminderHour = stmt.getInt(26),
            freqPatternReminderMin = stmt.getInt(27)
        )
    }
}
