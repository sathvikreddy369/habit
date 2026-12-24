package com.habit1.app.platform.network

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.habit1.app.HabitApplication
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One network-constrained job per local day. Android holds it while offline. */
class LeetCodeSyncScheduler(private val context: Context) {
    private val jobs = context.getSystemService(JobScheduler::class.java)

    fun ensureScheduled(lastCheckMillis: Long?) {
        if (jobs.getPendingJob(JOB_ID) == null) schedule(lastCheckMillis)
    }

    fun schedule(lastCheckMillis: Long?) {
        val now = System.currentTimeMillis()
        val due = nextCheckMillis(now, lastCheckMillis)
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, LeetCodeSyncService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency((due - now).coerceAtLeast(0))
            .build()
        jobs.schedule(job)
    }

    fun cancel() = jobs.cancel(JOB_ID)

    companion object {
        private const val JOB_ID = 72_001

        internal fun nextCheckMillis(now: Long, lastCheck: Long?, zone: ZoneId = ZoneId.systemDefault()): Long {
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val due = today.atTime(5, 45).atZone(zone).toInstant().toEpochMilli()
            if (lastCheck != null && lastCheck in due..now) {
                return today.plusDays(1).atTime(5, 45).atZone(zone).toInstant().toEpochMilli()
            }
            return maxOf(now, due)
        }
    }
}

class LeetCodeSyncService : JobService() {
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val container = (application as HabitApplication).container
        running = CoroutineScope(Dispatchers.Main).launch {
            val started = System.currentTimeMillis()
            var enabled = false
            try {
                val prefs = container.userPreferences.userPreferencesFlow.first()
                enabled = prefs.leetcodeSyncEnabled
                if (enabled && LeetCodeSyncScheduler.nextCheckMillis(started, prefs.leetcodeLastCheckEpochMillis) <= started) {
                    container.leetCodeSyncCoordinator.syncToday(nowEpochMillis = started, refreshProblem = true)
                }
            } finally {
                if (running?.isActive == true) {
                    jobFinished(params, false)
                    if (enabled) container.leetCodeSyncScheduler.schedule(started)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        running = null
        // Android reschedules stopped work with its original network constraint.
        return true
    }
}
