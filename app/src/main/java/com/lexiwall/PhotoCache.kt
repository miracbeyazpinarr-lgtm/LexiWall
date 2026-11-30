package com.lexiwall

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * Kelime başına fotoğraf önbelleği. Sıradaki birkaç kelimenin fotoğrafı arka planda
 * önceden indirilir; böylece kaydırınca resim beklemeden gelir.
 */
object PhotoCache {
    private const val MAX_FILES = 40
    private const val AHEAD = 4
    private val worker = Executors.newSingleThreadExecutor()
    private val pending = HashSet<Int>()

    private fun dir(context: Context) = File(context.filesDir, "photos").apply { mkdirs() }
    private fun img(context: Context, id: Int) = File(dir(context), "$id.jpg")
    private fun meta(context: Context, id: Int) = File(dir(context), "$id.txt")

    fun has(context: Context, id: Int) = img(context, id).exists()

    /** Önbellekteki fotoğraf; yoksa null. */
    fun load(context: Context, id: Int): FetchedImage? {
        val f = img(context, id)
        if (!f.exists()) return null
        val bmp = BitmapFactory.decodeFile(f.path) ?: return null
        f.setLastModified(System.currentTimeMillis())
        val credit = runCatching { meta(context, id).readText() }.getOrDefault("")
        return FetchedImage(bmp, credit)
    }

    /** Önbellekten verir, yoksa indirir ve kaydeder. */
    fun get(context: Context, prefs: Prefs, word: Word): FetchedImage? {
        load(context, word.id)?.let { return it }
        val (w, h) = WallpaperUpdater.screenSize(context, prefs)
        val fetched = runCatching { ImageFetcher.fetch(word.imageQuery, prefs.pexelsKey, w, h) }.getOrNull()
            ?: return null
        runCatching { store(context, word.id, fetched) }
        return fetched
    }

    private fun store(context: Context, id: Int, image: FetchedImage) {
        val f = img(context, id)
        val tmp = File(f.path + ".tmp")
        FileOutputStream(tmp).use { image.bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        tmp.renameTo(f)
        meta(context, id).writeText(image.credit)
        trim(context)
    }

    private fun trim(context: Context) {
        val files = dir(context).listFiles { f -> f.name.endsWith(".jpg") } ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach {
            it.delete()
            File(it.path.removeSuffix(".jpg") + ".txt").delete()
        }
    }

    fun clear(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
    }

    /** Sırada görünecek kelimeler: geçmişte bir önceki/sonrakiler ve destenin başı. */
    private fun upcoming(prefs: Prefs): List<Int> {
        val ids = LinkedHashSet<Int>()
        if (prefs.currentWordId >= 0) ids += prefs.currentWordId
        val history = prefs.history
        val pos = prefs.historyPos
        for (i in pos + 1 until minOf(history.size, pos + 1 + AHEAD)) ids += history[i]
        if (pos - 1 in history.indices) ids += history[pos - 1]
        prefs.deck.take(AHEAD).forEach { ids += it }
        return ids.toList()
    }

    /** Sıradaki kelimelerin fotoğraflarını arka planda indirir. */
    fun prefetch(context: Context) {
        val app = context.applicationContext
        val prefs = Prefs(app)
        if (!prefs.useOnlineImages) return
        val todo = upcoming(prefs).filter { !has(app, it) }
        synchronized(pending) {
            todo.filter { pending.add(it) }
        }.forEach { id ->
            worker.execute {
                try {
                    if (!has(app, id)) {
                        WordRepository.byId(app, id)?.let { w -> get(app, prefs, w)?.bitmap?.recycle() }
                    }
                } catch (_: Throwable) {
                } finally {
                    synchronized(pending) { pending.remove(id) }
                }
            }
        }
    }
}
