package com.lexiwall

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Telefon yeniden başlayınca / uygulama güncellenince zamanlamayı garantiye alır. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.apply(context)
        LockService.sync(context)
        val prefs = Prefs(context)
        WordRepository.byId(context, prefs.currentWordId)?.let { runCatching { CardNotifier.show(context, it) } }
    }
}
