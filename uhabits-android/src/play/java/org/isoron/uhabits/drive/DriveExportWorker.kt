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
import java.time.LocalDate

/**
 * WorkManager worker that exports habits to Google Drive as
 * `LoopHabitTracker/exports/habits-YYYY-MM-DD.zip` and `latest.zip`
 * containing `Habits.csv`, `Checkmarks.csv`, and `Scores.csv`
 * using the same CSV schema produced by manual export (`HabitsCSVExporter`).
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

        val zipBytes = try {
            val app = applicationContext as HabitsApplication
            val habitList = app.component.habitList
            HabitsCSVExporter(habitList, habitList.toList()).writeSummaryArchive()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate CSV archive for Drive export", e)
            val message = e.message ?: applicationContext.getString(R.string.drive_export_error_no_habits)
            prefs.recordError(message, nowMillis, attempt)
            return@withContext Result.failure()
        }

        val contentHash = DriveExportHash.sha256Hex(zipBytes)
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
            val datedFilename = DriveExportConstants.datedFilename(LocalDate.now())

            driveClient.upsertZipFile(exportsFolderId, datedFilename, zipBytes)
            driveClient.upsertZipFile(exportsFolderId, DriveExportConstants.LATEST_FILENAME, zipBytes)

            prefs.recordSuccess(nowMillis, contentHash)
            Log.i(TAG, "Exported $datedFilename and latest.zip to Google Drive")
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
