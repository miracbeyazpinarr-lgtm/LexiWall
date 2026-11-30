package com.lexiwall

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.display.DisplayManager
import android.util.DisplayMetrics
import android.view.Display
import java.io.File
import java.io.FileOutputStream

/** Kelime seçer, fotoğraf bulur, duvar kağıdını çizer ve uygular. */
object WallpaperUpdater {
    private val lock = Any()

    fun previewFile(context: Context) = File(context.filesDir, "preview.jpg")
    private fun photoFile(context: Context) = File(context.filesDir, "photo.jpg")

    /** Yeni bir kelimeye geçer. */
    fun showNext(context: Context): Word = synchronized(lock) {
        val prefs = Prefs(context)
        val word = WordPicker.next(context, prefs)
        apply(context, prefs, word, reusePhoto = false)
        word
    }

    /** Ayar değişince mevcut kelimeyi (aynı fotoğrafla) yeniden çizer. */
    fun redrawCurrent(context: Context): Word? = synchronized(lock) {
        val prefs = Prefs(context)
        val word = WordRepository.byId(context, prefs.currentWordId) ?: return null
        apply(context, prefs, word, reusePhoto = true)
        word
    }

    private fun apply(context: Context, prefs: Prefs, word: Word, reusePhoto: Boolean) {
        val (w, h) = screenSize(context, prefs)
        var photo: Bitmap? = null
        var credit = ""
        if (prefs.useOnlineImages) {
            if (reusePhoto && photoFile(context).exists()) {
                photo = BitmapFactory.decodeFile(photoFile(context).path)
                credit = prefs.currentCredit
            } else {
                val fetched = runCatching { ImageFetcher.fetch(word.imageQuery, prefs.pexelsKey, w, h) }.getOrNull()
                if (fetched != null) {
                    photo = fetched.bitmap
                    credit = fetched.credit
                    runCatching { save(photo, photoFile(context), 90) }
                } else {
                    photoFile(context).delete()
                }
            }
        } else {
            photoFile(context).delete()
        }

        val bmp = WallpaperRenderer.render(word, photo, credit, w, h, prefs.position, prefs.showTranslation)
        val wm = WallpaperManager.getInstance(context)
        // Birçok üretici (Samsung, Xiaomi vb.) birleşik bayrağı (SYSTEM|LOCK) yalnızca ana ekrana
        // uygular; bu yüzden ana ve kilit ekranını ayrı ayrı ayarlıyoruz.
        if (prefs.target == 0 || prefs.target == 1) {
            wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM)
        }
        if (prefs.target == 0 || prefs.target == 2) {
            wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_LOCK)
        }

        val preview = Bitmap.createScaledBitmap(bmp, w / 2, h / 2, true)
        save(preview, previewFile(context), 88)
        preview.recycle()
        bmp.recycle()
        photo?.recycle()

        prefs.currentWordId = word.id
        prefs.currentCredit = credit
        prefs.lastChange = System.currentTimeMillis()
        prefs.lastError = ""
        prefs.shownCount = prefs.shownCount + 1
    }

    private fun save(bmp: Bitmap, file: File, quality: Int) {
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        tmp.renameTo(file)
    }

    @Suppress("DEPRECATION")
    fun screenSize(context: Context, prefs: Prefs): Pair<Int, Int> {
        var w = prefs.screenWidth
        var h = prefs.screenHeight
        if (w <= 0 || h <= 0) {
            val dm = context.getSystemService(DisplayManager::class.java)
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            val m = DisplayMetrics()
            display?.getRealMetrics(m)
            w = m.widthPixels
            h = m.heightPixels
        }
        if (w <= 0 || h <= 0) {
            w = 1080; h = 2400
        }
        // Dikey kullanıma göre ayarla ve aşırı büyük ekranlarda belleği koru.
        if (w > h) { val t = w; w = h; h = t }
        if (w > 1600) { h = h * 1600 / w; w = 1600 }
        return w to h
    }
}
