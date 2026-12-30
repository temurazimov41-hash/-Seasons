package com.example.data

import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Battery-friendly background weather synchronizer using native Android JobScheduler.
 * Zero extra dependencies, honors Doze and network constraints, updates cached city weather hourly.
 */
@SuppressLint("SpecifyJobSchedulerIdRange")
class WeatherSyncJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        syncJob?.cancel()
        syncJob = scope.launch {
            var shouldReschedule = false
            try {
                val settingsRepo = SettingsRepository(applicationContext)
                val weatherRepo = WeatherRepository(settingsRepo)
                val city = settingsRepo.settingsFlow.first().city
                val result = weatherRepo.fetchWeather(city)
                shouldReschedule = result.isFailure
            } catch (_: Exception) {
                shouldReschedule = true
            } finally {
                jobFinished(params, shouldReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        syncJob?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 4102
        private const val SYNC_INTERVAL_MS = 60L * 60L * 1000L // hourly background sync

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (scheduler.getPendingJob(JOB_ID) != null) return
            val component = ComponentName(context, WeatherSyncJobService::class.java)
            val info = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(SYNC_INTERVAL_MS)
                .setPersisted(false)
                .build()
            runCatching { scheduler.schedule(info) }
        }
    }
}
