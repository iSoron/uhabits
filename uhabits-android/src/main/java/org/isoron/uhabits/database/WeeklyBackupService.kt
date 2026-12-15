/*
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

package org.isoron.uhabits.database

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.isoron.platform.time.DateUtils.DAY_LENGTH
import org.isoron.platform.time.DateUtils.HOUR_LENGTH
import java.io.IOException

class WeeklyBackupService : JobService() {
    private val scope = MainScope()
    private var backup: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        backup = scope.launch {
            val retry = withContext(Dispatchers.IO) {
                try {
                    AutoBackup(applicationContext).run()
                    false
                } catch (e: IOException) {
                    Log.e("WeeklyBackup", "Backup failed; retrying", e)
                    true
                } catch (e: SecurityException) {
                    Log.e("WeeklyBackup", "Backup folder permission lost", e)
                    false
                }
            }
            jobFinished(params, retry)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        backup?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 1

        private fun scheduler(context: Context) =
            context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler

        fun isScheduled(context: Context) = scheduler(context).getPendingJob(JOB_ID) != null

        fun setScheduled(context: Context, enabled: Boolean): Boolean {
            val scheduler = scheduler(context)
            if (!enabled) {
                scheduler.cancel(JOB_ID)
                return true
            }
            val service = ComponentName(context, WeeklyBackupService::class.java)
            val job = JobInfo.Builder(JOB_ID, service)
                .setPeriodic(7 * DAY_LENGTH, HOUR_LENGTH)
                .setPersisted(true)
                .setBackoffCriteria(HOUR_LENGTH, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build()
            return scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS
        }
    }
}
