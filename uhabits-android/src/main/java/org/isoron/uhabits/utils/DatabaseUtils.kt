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
package org.isoron.uhabits.utils

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import org.isoron.platform.time.DateFormats.Companion.getBackupDateFormat
import org.isoron.uhabits.HabitsApplication.Companion.isTestMode
import org.isoron.uhabits.HabitsDatabaseOpener
import org.isoron.uhabits.core.DATABASE_FILENAME
import org.isoron.uhabits.core.DATABASE_VERSION
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.text.SimpleDateFormat

object DatabaseUtils {
    private var opener: HabitsDatabaseOpener? = null

    @JvmStatic
    fun getDatabaseFile(context: Context): File {
        val databaseFilename = databaseFilename
        val root = context.filesDir.path
        return File("$root/../databases/$databaseFilename")
    }

    private val databaseFilename: String
        get() {
            var databaseFilename: String = DATABASE_FILENAME
            if (isTestMode()) databaseFilename = "test.db"
            return databaseFilename
        }

    fun initializeDatabase(context: Context?) {
        opener = HabitsDatabaseOpener(
            context!!,
            databaseFilename,
            DATABASE_VERSION
        )
    }

    @JvmStatic
    @Throws(IOException::class)
    fun saveDatabaseCopy(context: Context, dir: File): String {
        val dateFormat: SimpleDateFormat = getBackupDateFormat()
        val date = dateFormat.format(System.currentTimeMillis())
        val filename = "${dir.absolutePath}/Loop Habits Backup $date.db"
        Log.i("DatabaseUtils", "Writing: $filename")
        val snapshot = createSnapshot(context, dir)
        if (!snapshot.renameTo(File(filename))) {
            snapshot.delete()
            throw IOException("Unable to publish backup")
        }
        return filename
    }

    @JvmStatic
    @Throws(IOException::class)
    fun saveDatabaseCopy(context: Context, dir: DocumentFile): String {
        val dateFormat: SimpleDateFormat = getBackupDateFormat()
        val date = dateFormat.format(System.currentTimeMillis())
        val snapshot = createSnapshot(context, context.cacheDir)
        try {
            val file = dir.createFile("application/octet-stream", "Loop Habits Backup $date.db")
                ?: throw IOException("Unable to create backup file")
            try {
                val stream = context.contentResolver.openOutputStream(file.uri)
                    ?: throw IOException("Unable to open backup file")
                stream.use { output ->
                    FileInputStream(snapshot).use { it.copyTo(output) }
                }
                return file.uri.toString()
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        } finally {
            snapshot.delete()
        }
    }

    // Block SQLite writes only for the local copy, never while uploading to a provider.
    private fun createSnapshot(context: Context, dir: File): File {
        val db = openDatabase()
        val snapshot = File.createTempFile("loop-", ".tmp", dir)
        try {
            db.beginTransaction()
            try {
                getDatabaseFile(context).copyTo(snapshot, overwrite = true)
            } finally {
                db.endTransaction()
            }
            return snapshot
        } catch (e: Exception) {
            snapshot.delete()
            throw e
        }
    }

    fun openDatabase(): SQLiteDatabase {
        checkNotNull(opener)
        return opener!!.writableDatabase
    }
}
