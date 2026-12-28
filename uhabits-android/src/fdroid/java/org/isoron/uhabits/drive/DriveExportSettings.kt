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

import android.content.SharedPreferences
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat

/**
 * No-op settings binder for the F-Droid flavor, which omits Google Drive
 * preferences, Google Play Services, and network permissions.
 */
class DriveExportSettings {
    fun attach(fragment: PreferenceFragmentCompat) {
        // No-op in F-Droid flavor.
    }

    fun onResume(sharedPrefs: SharedPreferences?) {
        // No-op in F-Droid flavor.
    }

    fun onPause() {
        // No-op in F-Droid flavor.
    }

    fun onPreferenceTreeClick(preference: Preference): Boolean = false

    fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        // No-op in F-Droid flavor.
    }
}
