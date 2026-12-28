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

import java.security.MessageDigest
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object DriveExportConstants {
    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val ROOT_FOLDER_NAME = "LoopHabitTracker"
    const val EXPORTS_FOLDER_NAME = "exports"
    const val LATEST_FILENAME = "latest.zip"
    const val ZIP_MIME_TYPE = "application/zip"
    const val CSV_MIME_TYPE = "text/csv"
    const val HABITS_CSV_FILENAME = "Habits.csv"
    const val CHECKMARKS_CSV_FILENAME = "Checkmarks.csv"
    const val SCORES_CSV_FILENAME = "Scores.csv"
    val EXPORT_CSV_FILENAMES = listOf(
        HABITS_CSV_FILENAME,
        CHECKMARKS_CSV_FILENAME,
        SCORES_CSV_FILENAME
    )
    const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
    const val TARGET_EXPORT_HOUR_LOCAL = 2
    const val TARGET_EXPORT_MINUTE_LOCAL = 0
    const val MAX_RETRY_ATTEMPTS = 5
    const val UNIQUE_PERIODIC_WORK_NAME = "google_drive_daily_csv_export"
    const val UNIQUE_ONE_TIME_WORK_NAME = "google_drive_immediate_csv_export"
    const val KEY_FORCE_UPLOAD = "force_upload"

    const val PREF_ENABLED = "pref_drive_auto_export_enabled"
    const val PREF_ACCOUNT = "pref_drive_account"
    const val PREF_WIFI_ONLY = "pref_drive_wifi_only"
    const val PREF_CHARGING_ONLY = "pref_drive_charging_only"
    const val PREF_SKIP_UNCHANGED = "pref_drive_skip_unchanged"
    const val PREF_STATUS = "pref_drive_status"
    const val PREF_CONNECTED = "pref_drive_connected"
    const val PREF_ACCOUNT_EMAIL = "pref_drive_account_email"
    const val PREF_LAST_SUCCESS_AT = "pref_drive_last_success_at"
    const val PREF_LAST_SKIPPED_AT = "pref_drive_last_skipped_at"
    const val PREF_LAST_ERROR = "pref_drive_last_error"
    const val PREF_LAST_ERROR_AT = "pref_drive_last_error_at"
    const val PREF_LAST_CONTENT_HASH = "pref_drive_last_content_hash"
    const val PREF_LAST_ATTEMPT_COUNT = "pref_drive_last_attempt_count"
    const val PREF_AUTH_REQUIRED = "pref_drive_auth_required"

    fun datedFilename(date: LocalDate): String {
        return "habits-${date.format(DateTimeFormatter.ISO_LOCAL_DATE)}.zip"
    }
}

object DriveExportTiming {
    /**
     * Computes milliseconds from [now] until the next occurrence of
     * [targetHour]:[targetMinute] in [now]'s local time zone.
     *
     * Always returns a strictly positive delay so periodic WorkManager
     * schedules target the upcoming local window (e.g., ~2:00 AM).
     */
    fun computeInitialDelayMillis(
        now: ZonedDateTime,
        targetHour: Int = DriveExportConstants.TARGET_EXPORT_HOUR_LOCAL,
        targetMinute: Int = DriveExportConstants.TARGET_EXPORT_MINUTE_LOCAL
    ): Long {
        var nextRun = now
            .withHour(targetHour)
            .withMinute(targetMinute)
            .withSecond(0)
            .withNano(0)
        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusDays(1)
        }
        return Duration.between(now, nextRun).toMillis().coerceAtLeast(1L)
    }
}

object DriveExportHash {
    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            hex.append(String.format("%02x", b))
        }
        return hex.toString()
    }
}
