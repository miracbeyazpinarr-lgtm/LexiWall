package com.lexiwall

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Kilit ekranı kartındaki düğmeleri işler. */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val NEXT = "com.lexiwall.NEXT"
        const val PREV = "com.lexiwall.PREV"
        const val KNOW = "com.lexiwall.KNOW"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                when (intent.action) {
                    NEXT -> WallpaperUpdater.showNext(app)
                    PREV -> WallpaperUpdater.showPrevious(app)
                    KNOW -> {
                        val prefs = Prefs(app)
                        if (prefs.currentWordId >= 0) WordPicker.markKnown(prefs, prefs.currentWordId)
                        WallpaperUpdater.showNext(app)
                    }
                }
            } catch (e: Throwable) {
                Prefs(app).lastError = e.toString()
            } finally {
                pending.finish()
            }
        }.start()
    }
}
