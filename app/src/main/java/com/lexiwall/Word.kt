package com.lexiwall

import android.content.Context
import org.json.JSONArray

/** Kelime kategorisi. */
enum class Category(val key: String, val label: String) {
    ACADEMIC("academic", "Akademik"),
    PHRASAL("phrasal", "Phrasal verb"),
    SCIENCE("science", "Fen terimi");

    companion object {
        fun of(key: String): Category = entries.firstOrNull { it.key == key } ?: ACADEMIC
    }
}

/** Sınavlarda çıkma sıklığı (tahmini): 3 = çok sık, 2 = sık, 1 = orta. */
fun frequencyLabel(f: Int): String = when (f) {
    3 -> "Çok sık"
    2 -> "Sık"
    else -> "Orta"
}

data class Word(
    val id: Int,
    val word: String,
    val ipa: String,
    val pos: String,
    val tr: String,
    val synonyms: List<String>,
    val example: String,
    val exampleTr: String,
    val category: Category,
    val frequency: Int,
    val imageQuery: String,
)

object WordRepository {
    @Volatile
    private var cache: List<Word>? = null

    fun all(context: Context): List<Word> {
        cache?.let { return it }
        val text = context.assets.open("words.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val list = parse(text)
        cache = list
        return list
    }

    fun parse(json: String): List<Word> {
        val arr = JSONArray(json)
        val out = ArrayList<Word>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val syn = o.optJSONArray("syn")
            val synonyms = if (syn == null) emptyList() else (0 until syn.length()).map { syn.getString(it) }
            out += Word(
                id = i,
                word = o.getString("w"),
                ipa = o.optString("ipa"),
                pos = o.optString("pos"),
                tr = o.getString("tr"),
                synonyms = synonyms,
                example = o.optString("ex"),
                exampleTr = o.optString("exTr"),
                category = Category.of(o.optString("cat")),
                frequency = o.optInt("f", 2),
                imageQuery = o.optString("img").ifBlank { o.getString("w") },
            )
        }
        return out
    }

    fun byId(context: Context, id: Int): Word? = all(context).getOrNull(id)
}
