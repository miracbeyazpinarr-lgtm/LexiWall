package com.lexiwall

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.graphics.Typeface

/**
 * Kilit ekranında (ve bildirim panelinde) duran, dokunulabilir kelime kartı.
 * Düğmeler: ◀ Önceki · ✓ Biliyorum · Sonraki ▶
 */
object CardNotifier {
    private const val CHANNEL = "word_card"
    const val ID = 7

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "Kilit ekranı kelime kartı", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Kilit ekranında güncel kelimeyi ve Önceki / Biliyorum / Sonraki düğmelerini gösterir."
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(ch)
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun cancel(context: Context) {
        if (Prefs(context).lockMode) return // ön plan servisi bildirimi; servis yönetir
        context.getSystemService(NotificationManager::class.java)?.cancel(ID)
    }

    fun show(context: Context, word: Word) {
        val prefs = Prefs(context)
        if (!canPost(context) || (!prefs.lockCard && !prefs.lockMode)) {
            cancel(context); return
        }
        context.getSystemService(NotificationManager::class.java)?.notify(ID, build(context, word))
    }

    /** Ön plan servisi için de kullanılan bildirim. Kart kapalıysa sade bir bildirim döner. */
    fun build(context: Context, word: Word?): Notification {
        ensureChannel(context)
        val prefs = Prefs(context)
        if (word == null || !prefs.lockCard) {
            return Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_word)
                .setContentTitle("LexiWall kilit ekranı modu açık")
                .setContentText("Ekranı açtığında kelime kartın seni bekliyor.")
                .setOngoing(true)
                .setShowWhen(false)
                .setContentIntent(openIntent(context))
                .build()
        }
        val accent = WallpaperRenderer.styleFor(word.category).accent

        val title = SpannableStringBuilder(word.word).apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append("  —  ").append(word.tr)
        }
        val body = SpannableStringBuilder()
        if (word.ipa.isNotBlank()) body.append(word.ipa).append("  ·  ")
        body.append(word.pos).append("  ·  ").append(frequencyLabel(word.frequency)).append("\n")
        if (word.synonyms.isNotEmpty()) body.append("≈ ").append(word.synonyms.joinToString(", ")).append("\n")
        if (word.example.isNotBlank()) {
            body.append("\n")
            val start = body.length
            body.append(WallpaperRenderer.highlight(word.example, word.word, accent))
            body.setSpan(StyleSpan(Typeface.ITALIC), start, body.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (prefs.showTranslation && word.exampleTr.isNotBlank()) body.append("\n").append(word.exampleTr)

        val open = openIntent(context)

        val b = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_word)
            .setColor(accent)
            .setContentTitle(title)
            .setContentText(word.tr + " · " + word.example)
            .setStyle(Notification.BigTextStyle().bigText(body).setBigContentTitle(title))
            .setSubText(word.category.label)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .setContentIntent(open)

        if (WallpaperUpdater.canGoBack(prefs)) {
            b.addAction(action(context, ActionReceiver.PREV, "◀ Önceki", 1))
        }
        b.addAction(action(context, ActionReceiver.KNOW, "✓ Biliyorum", 2))
        b.addAction(action(context, ActionReceiver.NEXT, "Sonraki ▶", 3))

        return b.build()
    }

    private fun openIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, StudyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )


    private fun action(context: Context, act: String, label: String, req: Int): Notification.Action {
        val pi = PendingIntent.getBroadcast(
            context, req, Intent(context, ActionReceiver::class.java).setAction(act),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_stat_word), label, pi).build()
    }
}
