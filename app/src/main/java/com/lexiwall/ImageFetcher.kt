package com.lexiwall

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** İnternetten indirilen fotoğraf ve lisans/künye bilgisi. */
class FetchedImage(val bitmap: Bitmap, val credit: String)

/**
 * Kelimeyle ilgili lisanslı fotoğraf bulur.
 * - Pexels API anahtarı girilmişse Pexels (ücretsiz, yüksek kalite).
 * - Yoksa Openverse (anahtarsız, Creative Commons lisanslı görseller).
 */
object ImageFetcher {
    private const val UA = "LexiWall/0.1 (Android; educational wallpaper app)"

    fun fetch(query: String, pexelsKey: String, targetW: Int, targetH: Int): FetchedImage? {
        val candidates = mutableListOf<Cand>()
        if (pexelsKey.isNotBlank()) {
            runCatching { candidates += pexels(query, pexelsKey, targetW, targetH) }
        }
        if (candidates.isEmpty()) {
            runCatching { candidates += openverse(query, tall = true) }
            if (candidates.size < 8) runCatching { candidates += openverse(query, tall = false) }
        }
        if (candidates.isEmpty()) return null
        // Başlığı/etiketleri aramadaki kelimelerle en çok eşleşen fotoğrafları öne al;
        // eşit puanlılar arasında rastgele seç ki her seferinde aynı fotoğraf gelmesin.
        val terms = tokens(query)
        val scored = candidates.distinctBy { it.url }.mapIndexed { i, c ->
            val text = tokens(c.text)
            val hits = terms.count { t -> text.any { it == t || it.startsWith(t) || t.startsWith(it) && it.length >= 4 } }
            // Arama motorunun kendi sıralamasına da biraz ağırlık ver.
            c to (hits * 10 - i).toDouble() + Math.random() * 6
        }.sortedByDescending { it.second }.map { it.first }
        for ((url, credit) in scored.take(5).map { it.url to it.credit }) {
            val bmp = runCatching { download(url, targetW, targetH) }.getOrNull()
            if (bmp != null) return FetchedImage(bmp, credit)
        }
        return null
    }

    private class Cand(val url: String, val credit: String, val text: String)

    private val STOP = setOf("the", "a", "an", "of", "and", "with", "in", "on", "at", "to", "for", "photo", "image")

    private fun tokens(s: String): List<String> =
        s.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length > 2 && it !in STOP }
            .map { it.removeSuffix("s") }

    private fun pexels(query: String, key: String, w: Int, h: Int): List<Cand> {
        val url = "https://api.pexels.com/v1/search?orientation=portrait&per_page=15&query=" + enc(query)
        val json = JSONObject(getText(url, mapOf("Authorization" to key)))
        val photos = json.getJSONArray("photos")
        val out = ArrayList<Cand>()
        for (i in 0 until photos.length()) {
            val p = photos.getJSONObject(i)
            val original = p.getJSONObject("src").getString("original")
            val sized = "$original?auto=compress&cs=tinysrgb&fit=crop&w=$w&h=$h"
            out += Cand(sized, "Fotoğraf: ${p.optString("photographer")} / Pexels", p.optString("alt") + " " + p.optString("url"))
        }
        return out
    }

    private fun openverse(query: String, tall: Boolean): List<Cand> {
        val sb = StringBuilder("https://api.openverse.org/v1/images/?page_size=20&mature=false&category=photograph&q=")
        sb.append(enc(query))
        if (tall) sb.append("&aspect_ratio=tall")
        val json = JSONObject(getText(sb.toString(), emptyMap()))
        val results = json.getJSONArray("results")
        val out = ArrayList<Cand>()
        for (i in 0 until results.length()) {
            val r = results.getJSONObject(i)
            val width = r.optInt("width", 0)
            val height = r.optInt("height", 0)
            if (width in 1..799 || height in 1..799) continue
            val url = r.optString("url")
            if (url.isBlank()) continue
            val creator = r.optString("creator").takeIf { it.isNotBlank() && it != "null" } ?: "bilinmiyor"
            val license = r.optString("license").uppercase()
            val version = r.optString("license_version")
            val lic = if (license == "CC0" || license == "PDM") license else "CC $license $version".trim()
            val tags = r.optJSONArray("tags")
            val tagText = StringBuilder(r.optString("title"))
            if (tags != null) for (t in 0 until tags.length()) tagText.append(' ').append(tags.optJSONObject(t)?.optString("name") ?: "")
            out += Cand(url, "Fotoğraf: $creator · $lic · Openverse", tagText.toString())
        }
        return out
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun open(url: String, headers: Map<String, String>): HttpURLConnection {
        var current = url
        repeat(5) {
            val c = URL(current).openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", UA)
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: throw IllegalStateException("redirect")
                current = URL(URL(current), loc).toString()
                c.disconnect()
            } else if (code in 200..299) {
                return c
            } else {
                c.disconnect()
                throw IllegalStateException("HTTP $code")
            }
        }
        throw IllegalStateException("too many redirects")
    }

    private fun getText(url: String, headers: Map<String, String>): String {
        val c = open(url, headers)
        return try {
            c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun readAll(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > limit) throw IllegalStateException("image too large")
        }
        return out.toByteArray()
    }

    private fun download(url: String, targetW: Int, targetH: Int): Bitmap? {
        val c = open(url, emptyMap())
        val bytes = try {
            c.inputStream.use { readAll(it, 40 * 1024 * 1024) }
        } finally {
            c.disconnect()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetW && bounds.outHeight / (sample * 2) >= targetH) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}
