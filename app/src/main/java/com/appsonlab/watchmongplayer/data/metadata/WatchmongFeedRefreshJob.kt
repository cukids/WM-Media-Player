package com.appsonlab.watchmongplayer.data.metadata

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

internal class WatchmongFeedRefreshJob : JobService() {
    private var refresh: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        refresh = CoroutineScope(Dispatchers.Main).launch {
            val result = WatchmongDailyFeed.refresh(applicationContext)
            ensureActive()
            jobFinished(params, result.isFailure)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        refresh?.cancel()
        refresh = null
        return true
    }

    override fun onDestroy() {
        refresh?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 26033

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (scheduler.getPendingJob(JOB_ID) != null) return
            val component = ComponentName(context, WatchmongFeedRefreshJob::class.java)
            val daily = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .setPeriodic(TimeUnit.DAYS.toMillis(1), TimeUnit.HOURS.toMillis(1))
                .build()
            scheduler.schedule(daily)
        }
    }
}
