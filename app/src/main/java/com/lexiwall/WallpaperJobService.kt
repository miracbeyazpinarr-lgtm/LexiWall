package com.lexiwall

import android.app.job.JobParameters
import android.app.job.JobService

/** Belirli aralıklarla sistem tarafından çalıştırılır ve duvar kağıdını yeniler. */
class WallpaperJobService : JobService() {
    @Volatile
    private var worker: Thread? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val t = Thread {
            var retry = false
            try {
                WallpaperUpdater.showNext(applicationContext)
            } catch (e: Throwable) {
                Prefs(applicationContext).lastError = e.toString()
                retry = false
            }
            jobFinished(params, retry)
        }
        worker = t
        t.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true
}
