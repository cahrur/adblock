package com.mudahdeal.adblock.filter

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.mudahdeal.adblock.AdBlockApp
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Memperbarui blocklist secara berkala, hanya lewat jaringan tanpa kuota (Wi-Fi). */
class BlocklistUpdateJob : JobService() {
    override fun onStartJob(parameters: JobParameters): Boolean {
        thread(name = "blocklist-update") {
            val failed = try {
                (application as AdBlockApp).blocklists.updateAll(onlyStale = true)
                false
            } catch (e: IOException) {
                Log.w(TAG, "Pembaruan blocklist gagal", e)
                true
            }
            jobFinished(parameters, failed)
        }
        return true
    }

    override fun onStopJob(parameters: JobParameters) = true

    companion object {
        private const val TAG = "BlocklistUpdateJob"
        private const val JOB_ID = 1
        private const val INTERVAL_DAYS = 1L

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val interval = TimeUnit.DAYS.toMillis(INTERVAL_DAYS)
            if (scheduler.getPendingJob(JOB_ID)?.intervalMillis == interval) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, BlocklistUpdateJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setPeriodic(interval)
                .setPersisted(true)
                .build()
            scheduler.schedule(job)
        }
    }
}
