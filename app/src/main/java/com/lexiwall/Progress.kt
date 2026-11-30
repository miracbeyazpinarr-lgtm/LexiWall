package com.lexiwall

import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Günlük seri, bugünkü kelime sayısı ve sınav geri sayımı. */
object Progress {
    private fun today(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    private fun yesterday(): Int {
        val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** Kullanıcı bir kelimeye baktığında çağrılır. */
    @Synchronized
    fun touch(prefs: Prefs, countWord: Boolean) {
        val t = today()
        val last = prefs.lastActiveDay
        if (last != t) {
            prefs.streak = if (last == yesterday()) prefs.streak + 1 else 1
            prefs.lastActiveDay = t
            prefs.todayCount = 0
        }
        if (countWord) prefs.todayCount = prefs.todayCount + 1
    }

    fun todayCount(prefs: Prefs): Int = if (prefs.lastActiveDay == today()) prefs.todayCount else 0

    fun streak(prefs: Prefs): Int =
        if (prefs.lastActiveDay == today() || prefs.lastActiveDay == yesterday()) prefs.streak else 0

    /** Sınava kalan gün; tarih ayarlı değilse ya da geçtiyse null. */
    fun daysLeft(prefs: Prefs): Long? {
        if (prefs.examDate <= 0) return null
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val d = TimeUnit.MILLISECONDS.toDays(prefs.examDate - start)
        return if (d < 0) null else d
    }

    fun countdownText(prefs: Prefs): String? = daysLeft(prefs)?.let {
        if (it == 0L) "${prefs.examName} bugün, başarılar!" else "${prefs.examName}'ye $it gün"
    }
}
