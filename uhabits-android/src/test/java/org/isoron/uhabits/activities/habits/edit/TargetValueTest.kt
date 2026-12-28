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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TargetValueTest {
    @Test
    fun parsesValidTargets() {
        val cases = mapOf(
            "0" to 0.0,
            ".5" to 0.5,
            "0.5" to 0.5,
            "15" to 15.0,
            "1." to 1.0,
            "0.0" to 0.0
        )
        for ((input, expected) in cases) {
            assertEquals("input: $input", expected, parseTargetValue(input))
        }
    }

    @Test
    fun rejectsInvalidTargets() {
        val inputs = listOf(
            ".",
            "",
            "abc",
            "1.2.3",
            // decimal commas (e.g. from comma-decimal locales) are not supported yet
            "1,5",
            "NaN",
            "Infinity",
            "-Infinity"
        )
        for (input in inputs) {
            assertNull("input: $input", parseTargetValue(input))
        }
    }
}
