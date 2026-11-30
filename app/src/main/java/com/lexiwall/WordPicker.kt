package com.lexiwall

import android.content.Context

/**
 * Kelimeleri karıştırılmış bir deste halinde sırayla gösterir: bir tur bitmeden aynı kelime
 * tekrar gelmez. "Biliyorum" denen kelimeler desteden çıkar, "Tekrar göster" denenler
 * birkaç kelime sonra yeniden gelir.
 */
object WordPicker {
    fun eligible(context: Context, prefs: Prefs): List<Word> {
        val known = prefs.known
        val all = WordRepository.all(context)
        val list = all.filter {
            it.id !in known && prefs.isCategoryEnabled(it.category) && it.frequency >= prefs.minFrequency
        }
        // Filtreler her şeyi elerse yine de bir şey göster.
        return list.ifEmpty { all.filter { it.id !in known }.ifEmpty { all } }
    }

    @Synchronized
    fun next(context: Context, prefs: Prefs): Word {
        val eligible = eligible(context, prefs)
        val eligibleIds = eligible.map { it.id }.toSet()
        var deck = prefs.deck.filter { it in eligibleIds }.toMutableList()
        if (deck.isEmpty()) {
            // Sık çıkan kelimeler yeni turda biraz daha öne gelsin.
            deck = eligible.sortedByDescending { it.frequency * 10 + (0..25).random() }
                .map { it.id }.toMutableList()
            // Bir önceki kelime yeni turun başına denk gelmesin.
            if (deck.size > 1 && deck.first() == prefs.currentWordId) {
                deck.add(deck.removeAt(0))
            }
        }
        val id = deck.removeAt(0)
        prefs.deck = deck
        return WordRepository.byId(context, id) ?: eligible.first()
    }

    fun markKnown(prefs: Prefs, id: Int) {
        prefs.known = prefs.known + id
        prefs.deck = prefs.deck.filter { it != id }
    }

    fun repeatSoon(prefs: Prefs, id: Int, after: Int = 4) {
        val deck = prefs.deck.filter { it != id }.toMutableList()
        deck.add(minOf(after, deck.size), id)
        prefs.deck = deck
    }
}
