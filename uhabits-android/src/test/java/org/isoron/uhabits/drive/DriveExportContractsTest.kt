/*
 * Copyright (C) 2016-2026 Álinson Santos Xavier <git@axavier.org>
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
package org.isoron.uhabits.drive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DriveExportContractsTest {

    @Test
    fun datedFilename_usesIsoLocalDate() {
        val date = LocalDate.of(2026, 12, 28)
        assertEquals("habits-2026-12-28.zip", DriveExportConstants.datedFilename(date))
        assertEquals("latest.zip", DriveExportConstants.LATEST_FILENAME)
    }

    @Test
    fun csvExportConstants_includeAllStandardCsvFiles() {
        assertEquals("text/csv", DriveExportConstants.CSV_MIME_TYPE)
        assertEquals(
            listOf("Habits.csv", "Checkmarks.csv", "Scores.csv"),
            DriveExportConstants.EXPORT_CSV_FILENAMES
        )
    }

    @Test
    fun computeInitialDelay_before2am_schedulesSameDay() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 12, 28, 1, 30, 0, 0, zone)
        val delayMs = DriveExportTiming.computeInitialDelayMillis(now)
        assertEquals(Duration.ofMinutes(30).toMillis(), delayMs)
    }

    @Test
    fun computeInitialDelay_after2am_schedulesNextDay() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 12, 28, 3, 0, 0, 0, zone)
        val delayMs = DriveExportTiming.computeInitialDelayMillis(now)
        assertEquals(Duration.ofHours(23).toMillis(), delayMs)
    }

    @Test
    fun computeInitialDelay_exact2am_schedulesNextDay() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 12, 28, 2, 0, 0, 0, zone)
        val delayMs = DriveExportTiming.computeInitialDelayMillis(now)
        assertEquals(Duration.ofHours(24).toMillis(), delayMs)
    }

    @Test
    fun sha256Hex_isDeterministicAndDetectsChanges() {
        val a1 = DriveExportHash.sha256Hex("Position,Name\n001,Read\n".toByteArray())
        val a2 = DriveExportHash.sha256Hex("Position,Name\n001,Read\n".toByteArray())
        val b = DriveExportHash.sha256Hex("Position,Name\n001,Run\n".toByteArray())

        assertEquals(64, a1.length)
        assertEquals(a1, a2)
        assertNotEquals(a1, b)
    }
}
