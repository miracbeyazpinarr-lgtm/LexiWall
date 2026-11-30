package com.lexiwall

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context

object Scheduler {
    private const val JOB_PERIODIC = 1001
    const val JOB_NOW = 1002

    fun apply(context: Context) {
        val prefs = Prefs(context)
        val js = context.getSystemService(JobScheduler::class.java) ?: return
        if (!prefs.autoEnabled) {
            js.cancel(JOB_PERIODIC)
            return
        }
        val periodMs = prefs.intervalMinutes.coerceAtLeast(15) * 60_000L
        val existing = js.getPendingJob(JOB_PERIODIC)
        if (existing != null && existing.intervalMillis == periodMs) return
        val info = JobInfo.Builder(JOB_PERIODIC, ComponentName(context, WallpaperJobService::class.java))
            .setPeriodic(periodMs, minOf(periodMs / 3, 15 * 60_000L).coerceAtLeast(5 * 60_000L))
            .setPersisted(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
            .build()
        js.schedule(info)
    }
}
