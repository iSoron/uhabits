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

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager

class DriveExportPreferences(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(PreferenceManager.getDefaultSharedPreferences(context))

    var isEnabled: Boolean
        get() = prefs.getBoolean(DriveExportConstants.PREF_ENABLED, false)
        set(value) = prefs.edit().putBoolean(DriveExportConstants.PREF_ENABLED, value).apply()

    var isConnected: Boolean
        get() = prefs.getBoolean(DriveExportConstants.PREF_CONNECTED, false)
        set(value) = prefs.edit().putBoolean(DriveExportConstants.PREF_CONNECTED, value).apply()

    var accountEmail: String?
        get() = prefs.getString(DriveExportConstants.PREF_ACCOUNT_EMAIL, null)
        set(value) = prefs.edit().putString(DriveExportConstants.PREF_ACCOUNT_EMAIL, value).apply()

    var isAuthRequired: Boolean
        get() = prefs.getBoolean(DriveExportConstants.PREF_AUTH_REQUIRED, false)
        set(value) = prefs.edit().putBoolean(DriveExportConstants.PREF_AUTH_REQUIRED, value).apply()

    var wifiOnly: Boolean
        get() = prefs.getBoolean(DriveExportConstants.PREF_WIFI_ONLY, true)
        set(value) = prefs.edit().putBoolean(DriveExportConstants.PREF_WIFI_ONLY, value).apply()

    var chargingOnly: Boolean
        get() = prefs.getBoolean(DriveExportConstants.PREF_CHARGING_ONLY, false)
        set(value) = prefs.edit().putBoolean(DriveExportConstants.PREF_CHARGING_ONLY, value).apply()

    var skipIfUnchanged: Boolean
        get() = prefs.getBoolean(DriveExportConstants.PREF_SKIP_UNCHANGED, true)
        set(value) = prefs.edit().putBoolean(DriveExportConstants.PREF_SKIP_UNCHANGED, value).apply()

    val lastSuccessAt: Long
        get() = prefs.getLong(DriveExportConstants.PREF_LAST_SUCCESS_AT, 0L)

    val lastSkippedAt: Long
        get() = prefs.getLong(DriveExportConstants.PREF_LAST_SKIPPED_AT, 0L)

    val lastError: String?
        get() = prefs.getString(DriveExportConstants.PREF_LAST_ERROR, null)

    val lastErrorAt: Long
        get() = prefs.getLong(DriveExportConstants.PREF_LAST_ERROR_AT, 0L)

    val lastContentHash: String?
        get() = prefs.getString(DriveExportConstants.PREF_LAST_CONTENT_HASH, null)

    val lastAttemptCount: Int
        get() = prefs.getInt(DriveExportConstants.PREF_LAST_ATTEMPT_COUNT, 0)

    fun recordSuccess(timestampMillis: Long, contentHash: String) {
        prefs.edit()
            .putLong(DriveExportConstants.PREF_LAST_SUCCESS_AT, timestampMillis)
            .putString(DriveExportConstants.PREF_LAST_CONTENT_HASH, contentHash)
            .remove(DriveExportConstants.PREF_LAST_ERROR)
            .remove(DriveExportConstants.PREF_LAST_ERROR_AT)
            .remove(DriveExportConstants.PREF_LAST_SKIPPED_AT)
            .putInt(DriveExportConstants.PREF_LAST_ATTEMPT_COUNT, 0)
            .putBoolean(DriveExportConstants.PREF_AUTH_REQUIRED, false)
            .apply()
    }

    fun recordSkipped(timestampMillis: Long) {
        prefs.edit()
            .putLong(DriveExportConstants.PREF_LAST_SKIPPED_AT, timestampMillis)
            .remove(DriveExportConstants.PREF_LAST_ERROR)
            .remove(DriveExportConstants.PREF_LAST_ERROR_AT)
            .putInt(DriveExportConstants.PREF_LAST_ATTEMPT_COUNT, 0)
            .putBoolean(DriveExportConstants.PREF_AUTH_REQUIRED, false)
            .apply()
    }

    fun recordError(
        message: String,
        timestampMillis: Long,
        attemptCount: Int,
        authRequired: Boolean = false
    ) {
        prefs.edit()
            .putString(DriveExportConstants.PREF_LAST_ERROR, message)
            .putLong(DriveExportConstants.PREF_LAST_ERROR_AT, timestampMillis)
            .putInt(DriveExportConstants.PREF_LAST_ATTEMPT_COUNT, attemptCount)
            .putBoolean(DriveExportConstants.PREF_AUTH_REQUIRED, authRequired)
            .apply()
    }

    fun recordConnected(email: String?) {
        prefs.edit()
            .putBoolean(DriveExportConstants.PREF_CONNECTED, true)
            .putString(DriveExportConstants.PREF_ACCOUNT_EMAIL, email)
            .putBoolean(DriveExportConstants.PREF_AUTH_REQUIRED, false)
            .apply()
    }

    fun clearConnection() {
        prefs.edit()
            .putBoolean(DriveExportConstants.PREF_ENABLED, false)
            .putBoolean(DriveExportConstants.PREF_CONNECTED, false)
            .remove(DriveExportConstants.PREF_ACCOUNT_EMAIL)
            .putBoolean(DriveExportConstants.PREF_AUTH_REQUIRED, false)
            .remove(DriveExportConstants.PREF_LAST_CONTENT_HASH)
            .remove(DriveExportConstants.PREF_LAST_SKIPPED_AT)
            .remove(DriveExportConstants.PREF_LAST_ERROR)
            .remove(DriveExportConstants.PREF_LAST_ERROR_AT)
            .putInt(DriveExportConstants.PREF_LAST_ATTEMPT_COUNT, 0)
            .apply()
    }
}
