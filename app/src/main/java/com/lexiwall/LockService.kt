package com.lexiwall

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings

/**
 * Kilit ekranı modu: ekran kapanınca LexiWall kartını hazırlar, ekran açıldığında
 * telefonun kilit ekranının önünde tam ekran kelime kartı görünür.
 */
class LockService : Service() {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) maybeShowCard()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val prefs = Prefs(this)
        val word = WordRepository.byId(this, prefs.currentWordId)
        val n = CardNotifier.build(this, word)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(CardNotifier.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(CardNotifier.ID, n)
        }
        registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Prefs(this).lockMode) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun maybeShowCard() {
        val prefs = Prefs(this)
        if (!prefs.lockMode || !Settings.canDrawOverlays(this)) return
        val now = System.currentTimeMillis()
        if (prefs.lockEvery > 0 && now - prefs.lastLockShown < prefs.lockEvery * 60_000L) return
        prefs.lastLockShown = now
        runCatching {
            startActivity(
                Intent(this, LockCardActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
            )
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(receiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun sync(context: Context) {
            val prefs = Prefs(context)
            val i = Intent(context, LockService::class.java)
            if (prefs.lockMode) {
                runCatching { context.startForegroundService(i) }
            } else {
                context.stopService(i)
            }
        }
    }
}
