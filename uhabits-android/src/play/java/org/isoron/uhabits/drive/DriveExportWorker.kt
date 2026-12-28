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
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.core.io.HabitsCSVExporter
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * WorkManager worker that exports habits to Google Drive as
 * `LoopHabitTracker/exports/Habits.csv`, `Checkmarks.csv`, and `Scores.csv`
 * using the same CSV schema produced by manual export (`HabitsCSVExporter`),
 * deleting any previous exports so only the latest today's run remains.
 */
class DriveExportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = DriveExportPreferences(applicationContext)
        val forceUpload = inputData.getBoolean(DriveExportConstants.KEY_FORCE_UPLOAD, false)
        val attempt = runAttemptCount + 1
        val nowMillis = System.currentTimeMillis()

        if (!forceUpload && !prefs.isEnabled) {
            return@withContext Result.success()
        }
        if (!prefs.isConnected) {
            val message = applicationContext.getString(R.string.drive_export_error_auth_required)
            prefs.recordError(message, nowMillis, attempt, authRequired = true)
            return@withContext Result.failure()
        }

        val csvFiles = try {
            val app = applicationContext as HabitsApplication
            val habitList = app.component.habitList
            val exporter = HabitsCSVExporter(habitList, habitList.toList())
            listOf(
                DriveExportConstants.HABITS_CSV_FILENAME to exporter.writeHabitsCSV().toByteArray(StandardCharsets.UTF_8),
                DriveExportConstants.CHECKMARKS_CSV_FILENAME to exporter.writeCheckmarksCSV().toByteArray(StandardCharsets.UTF_8),
                DriveExportConstants.SCORES_CSV_FILENAME to exporter.writeScoresCSV().toByteArray(StandardCharsets.UTF_8)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate CSV files for Drive export", e)
            val message = e.message ?: applicationContext.getString(R.string.drive_export_error_no_habits)
            prefs.recordError(message, nowMillis, attempt)
            return@withContext Result.failure()
        }

        val combinedBytes = ByteArrayOutputStream().apply {
            for ((name, bytes) in csvFiles) {
                write(name.toByteArray(StandardCharsets.UTF_8))
                write(0)
                write(bytes)
                write(0)
            }
        }.toByteArray()
        val contentHash = DriveExportHash.sha256Hex(combinedBytes)
        if (!forceUpload && prefs.skipIfUnchanged && contentHash == prefs.lastContentHash) {
            Log.i(TAG, "Skipping Drive CSV export: content unchanged")
            prefs.recordSkipped(nowMillis)
            return@withContext Result.success()
        }

        try {
            val authProvider = GoogleDriveAuthProvider(applicationContext)
            val accessToken = authProvider.getAccessTokenBlocking(prefs.accountEmail)
            val driveClient = GoogleDriveApiClient(accessToken)
            val exportsFolderId = driveClient.ensureExportFolderPath()

            for ((fileName, bytes) in csvFiles) {
                driveClient.upsertCsvFile(exportsFolderId, fileName, bytes)
            }
            driveClient.deleteOtherFilesInFolder(
                exportsFolderId,
                DriveExportConstants.EXPORT_CSV_FILENAMES.toSet()
            )

            prefs.recordSuccess(nowMillis, contentHash)
            Log.i(TAG, "Exported ${DriveExportConstants.EXPORT_CSV_FILENAMES.joinToString()} to Google Drive")
            Result.success()
        } catch (e: DriveUploadException) {
            Log.w(TAG, "Drive CSV export failed (attempt=$attempt, retryable=${e.isRetryable})", e)
            if (e.authRequired) {
                val message = applicationContext.getString(R.string.drive_export_error_auth_required)
                prefs.recordError(message, nowMillis, attempt, authRequired = true)
                return@withContext Result.failure()
            }
            val rawMessage = e.message ?: "Upload failed"
            if (e.isRetryable && attempt < DriveExportConstants.MAX_RETRY_ATTEMPTS) {
                prefs.recordError(rawMessage, nowMillis, attempt)
                Result.retry()
            } else if (e.isRetryable) {
                val terminalMessage = applicationContext.getString(
                    R.string.drive_export_error_max_retries,
                    attempt,
                    rawMessage
                )
                prefs.recordError(terminalMessage, nowMillis, attempt)
                Result.failure()
            } else {
                prefs.recordError(rawMessage, nowMillis, attempt)
                Result.failure()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during Drive CSV export", e)
            val rawMessage = e.message ?: "Unexpected error"
            if (attempt < DriveExportConstants.MAX_RETRY_ATTEMPTS) {
                prefs.recordError(rawMessage, nowMillis, attempt)
                Result.retry()
            } else {
                prefs.recordError(rawMessage, nowMillis, attempt)
                Result.failure()
            }
        }
    }

    companion object {
        private const val TAG = "DriveExportWorker"
    }
}
