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
package org.isoron.uhabits.core.ui

import dev.mokkery.mock
import dev.mokkery.verify
import org.isoron.platform.time.getToday
import org.isoron.uhabits.core.BaseUnitTest
import org.isoron.uhabits.core.commands.CreateRepetitionCommand
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.Reminder
import org.isoron.uhabits.core.models.WeekdayList
import kotlin.test.BeforeTest
import kotlin.test.Test
import dev.mokkery.verify.VerifyMode.Companion.not as notCalled

class NotificationTrayTest : BaseUnitTest() {
    private lateinit var systemTray: NotificationTray.SystemTray
    private lateinit var habit: Habit

    @BeforeTest
    override fun setUp() {
        super.setUp()
        habit = fixtures.createEmptyHabit()
        habit.reminder = Reminder(8, 30, WeekdayList.EVERY_DAY)
        habitList.add(habit)
        systemTray = mock()
        val notificationTray = NotificationTray(taskRunner, commandRunner, mock(), systemTray)
        notificationTray.startListening()
        notificationTray.show(habit, getToday(), 0)
    }

    @Test
    fun testRepetitionOnNotificationDateRemovesNotification() {
        commandRunner.run(CreateRepetitionCommand(habitList, habit, getToday(), Entry.YES_MANUAL, ""))
        verify { systemTray.removeNotification(habit.id!!.toInt()) }
    }

    @Test
    fun testRepetitionOnAnotherDateKeepsNotification() {
        commandRunner.run(CreateRepetitionCommand(habitList, habit, getToday().minus(1), Entry.YES_MANUAL, ""))
        verify(notCalled) { systemTray.removeNotification(habit.id!!.toInt()) }
    }
}
