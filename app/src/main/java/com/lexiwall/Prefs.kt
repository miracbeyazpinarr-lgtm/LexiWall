package com.lexiwall

import android.content.Context
import android.content.SharedPreferences

/** Uygulama ayarları ve ilerleme durumu. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("lexiwall", Context.MODE_PRIVATE)

    var autoEnabled: Boolean
        get() = sp.getBoolean("auto", true)
        set(v) = sp.edit().putBoolean("auto", v).apply()

    /** Değişim aralığı (dakika). */
    var intervalMinutes: Int
        get() = sp.getInt("interval", 60)
        set(v) = sp.edit().putInt("interval", v).apply()

    /** 0 = ana + kilit, 1 = sadece ana ekran, 2 = sadece kilit ekranı */
    var target: Int
        get() = sp.getInt("target", 0)
        set(v) = sp.edit().putInt("target", v).apply()

    /** 0 = üst, 1 = orta, 2 = alt */
    var position: Int
        get() = sp.getInt("position", 1)
        set(v) = sp.edit().putInt("position", v).apply()

    var useOnlineImages: Boolean
        get() = sp.getBoolean("online", true)
        set(v) = sp.edit().putBoolean("online", v).apply()

    var pexelsKey: String
        get() = sp.getString("pexels", "") ?: ""
        set(v) = sp.edit().putString("pexels", v.trim()).apply()

    var showTranslation: Boolean
        get() = sp.getBoolean("showTr", true)
        set(v) = sp.edit().putBoolean("showTr", v).apply()

    /** En düşük sıklık: 1 = hepsi, 2 = sık ve üstü, 3 = sadece çok sık */
    var minFrequency: Int
        get() = sp.getInt("minFreq", 1)
        set(v) = sp.edit().putInt("minFreq", v).apply()

    fun isCategoryEnabled(c: Category): Boolean = sp.getBoolean("cat_" + c.key, true)
    fun setCategoryEnabled(c: Category, v: Boolean) = sp.edit().putBoolean("cat_" + c.key, v).apply()

    var currentWordId: Int
        get() = sp.getInt("current", -1)
        set(v) = sp.edit().putInt("current", v).apply()

    var currentCredit: String
        get() = sp.getString("credit", "") ?: ""
        set(v) = sp.edit().putString("credit", v).apply()

    var lastChange: Long
        get() = sp.getLong("lastChange", 0L)
        set(v) = sp.edit().putLong("lastChange", v).apply()

    var lastError: String
        get() = sp.getString("lastError", "") ?: ""
        set(v) = sp.edit().putString("lastError", v).apply()

    var shownCount: Int
        get() = sp.getInt("shownCount", 0)
        set(v) = sp.edit().putInt("shownCount", v).apply()

    var screenWidth: Int
        get() = sp.getInt("sw", 0)
        set(v) = sp.edit().putInt("sw", v).apply()

    var screenHeight: Int
        get() = sp.getInt("sh", 0)
        set(v) = sp.edit().putInt("sh", v).apply()

    var known: Set<Int>
        get() = decode(sp.getString("known", ""))
        set(v) = sp.edit().putString("known", v.joinToString(",")).apply()

    /** Gösterilen kelimelerin geçmişi (geri dönebilmek için). */
    var history: List<Int>
        get() = decodeList(sp.getString("history", ""))
        set(v) = sp.edit().putString("history", v.joinToString(",")).apply()

    var historyPos: Int
        get() = sp.getInt("historyPos", -1)
        set(v) = sp.edit().putInt("historyPos", v).apply()

    var lockCard: Boolean
        get() = sp.getBoolean("lockCard", true)
        set(v) = sp.edit().putBoolean("lockCard", v).apply()

    /** Kilit ekranı modu: ekran açılınca tam ekran kelime kartı. */
    var lockMode: Boolean
        get() = sp.getBoolean("lockMode", false)
        set(v) = sp.edit().putBoolean("lockMode", v).apply()

    /** Kilit ekranı kartı en fazla kaç dakikada bir gösterilsin (0 = her açılışta). */
    var lockEvery: Int
        get() = sp.getInt("lockEvery", 0)
        set(v) = sp.edit().putInt("lockEvery", v).apply()

    var lockShowClock: Boolean
        get() = sp.getBoolean("lockClock", true)
        set(v) = sp.edit().putBoolean("lockClock", v).apply()

    var lastLockShown: Long
        get() = sp.getLong("lastLock", 0L)
        set(v) = sp.edit().putLong("lastLock", v).apply()

    /** Sınav tarihi (epoch ms, 0 = ayarlı değil) ve adı. */
    var examDate: Long
        get() = sp.getLong("examDate", 0L)
        set(v) = sp.edit().putLong("examDate", v).apply()

    var examName: String
        get() = sp.getString("examName", "YDS") ?: "YDS"
        set(v) = sp.edit().putString("examName", v).apply()

    var streak: Int
        get() = sp.getInt("streak", 0)
        set(v) = sp.edit().putInt("streak", v).apply()

    var lastActiveDay: Int
        get() = sp.getInt("lastDay", 0)
        set(v) = sp.edit().putInt("lastDay", v).apply()

    var todayCount: Int
        get() = sp.getInt("todayCount", 0)
        set(v) = sp.edit().putInt("todayCount", v).apply()

    var quizBest: Int
        get() = sp.getInt("quizBest", 0)
        set(v) = sp.edit().putInt("quizBest", v).apply()

    /** Sesli okuma hızı (1.0 = normal). Varsayılan biraz yavaş, öğrenmeye uygun. */
    /** Kartın saydamlığı: 100 = tamamen buzlu/koyu, düşük değer = fotoğraf içinden görünür. */
    var cardOpacity: Int
        get() = sp.getInt("cardOpacity", 50)
        set(v) = sp.edit().putInt("cardOpacity", v).apply()

    var speechRate: Float
        get() = sp.getFloat("speechRate", 0.75f)
        set(v) = sp.edit().putFloat("speechRate", v).apply()

    var deck: List<Int>
        get() = decodeList(sp.getString("deck", ""))
        set(v) = sp.edit().putString("deck", v.joinToString(",")).apply()

    private fun decode(s: String?): Set<Int> = decodeList(s).toSet()
    private fun decodeList(s: String?): List<Int> =
        if (s.isNullOrBlank()) emptyList() else s.split(',').mapNotNull { it.toIntOrNull() }
}
