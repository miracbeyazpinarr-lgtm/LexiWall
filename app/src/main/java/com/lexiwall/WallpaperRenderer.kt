package com.lexiwall

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan

/** Duvar kağıdını çizer: arka plan fotoğrafı + buzlu cam görünümlü kelime kartı. */
object WallpaperRenderer {

    class Style(val bgTop: Int, val bgBottom: Int, val accent: Int)

    fun styleFor(c: Category): Style = when (c) {
        Category.ACADEMIC -> Style(0xFF1B2A4A.toInt(), 0xFF4A1F6B.toInt(), 0xFFFFC857.toInt())
        Category.PHRASAL -> Style(0xFF0F3443.toInt(), 0xFF14532D.toInt(), 0xFF7CF0C5.toInt())
        Category.SCIENCE -> Style(0xFF0B1A33.toInt(), 0xFF1F4E79.toInt(), 0xFF7CC8FF.toInt())
    }

    /**
     * @param position 0 = üst, 1 = orta, 2 = alt
     */
    fun render(
        word: Word,
        photo: Bitmap?,
        credit: String,
        width: Int,
        height: Int,
        position: Int,
        showTranslation: Boolean,
        cornerText: String? = null,
        cardOpacity: Int = 60,
    ): Bitmap {
        val w = width
        val h = height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val theme = styleFor(word.category)
        val opacity = cardOpacity.coerceIn(0, 100)
        // Kart saydamlaştıkça yazılar fotoğraf üstünde okunur kalsın diye gölge ekle.
        val textShadow = if (photo != null && opacity < 70) (70 - opacity) / 70f else 0f

        // ---- Arka plan ----
        if (photo != null) {
            drawCenterCrop(canvas, photo, w, h)
            val shade = Paint()
            shade.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0x40000000, 0x10000000, 0x66000000),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shade)
        } else {
            drawFallbackBackground(canvas, theme, w, h)
        }

        // ---- Metin düzenleri ----
        val pad = w * 0.06f
        val inner = w * 0.065f
        val cardW = w - 2 * pad
        val contentW = (cardW - 2 * inner).toInt()

        val sansMedium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val sans = Typeface.create("sans-serif", Typeface.NORMAL)
        val serifBold = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        val serifItalic = Typeface.create(Typeface.SERIF, Typeface.ITALIC)

        // Rozetler
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sansMedium; textSize = w * 0.029f; color = Color.WHITE
            letterSpacing = 0.04f
        }
        val badgeH = badgePaint.textSize * 2.0f

        // Kelime: tek satıra sığana kadar küçült
        val wordPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = serifBold; color = Color.WHITE
        }
        var ws = w * 0.125f
        wordPaint.textSize = ws
        while (wordPaint.measureText(word.word) > contentW && ws > w * 0.075f) {
            ws *= 0.95f
            wordPaint.textSize = ws
        }
        val shadowR = w * 0.012f
        fun TextPaint.shade(): TextPaint = apply {
            if (textShadow > 0f) setShadowLayer(shadowR, 0f, shadowR / 3f, ((0xE6 * textShadow).toInt() shl 24))
        }
        wordPaint.shade()
        val wordLayout = layout(word.word, wordPaint, contentW, 0.95f)

        val ipaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sans; textSize = w * 0.039f; color = 0xCCFFFFFF.toInt()
        }.shade()
        val ipaText = listOf(word.ipa.takeIf { it.isNotBlank() }, word.pos.takeIf { it.isNotBlank() })
            .filterNotNull().joinToString("   ·   ")
        val ipaLayout = layout(ipaText, ipaPaint, contentW)

        val trPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.BOLD); textSize = w * 0.056f; color = Color.WHITE
        }.shade()
        val trLayout = layout(word.tr, trPaint, contentW, 1.05f)

        val synPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sansMedium; textSize = w * 0.036f; color = theme.accent
        }.shade()
        val synLayout = if (word.synonyms.isEmpty()) null
        else layout("≈  " + word.synonyms.joinToString("  ·  "), synPaint, contentW, 1.1f)

        val exPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = serifItalic; textSize = w * 0.04f; color = 0xEEFFFFFF.toInt()
        }.shade()
        val exLayout = if (word.example.isBlank()) null
        else layout(highlight("“" + word.example + "”", word.word, theme.accent), exPaint, contentW, 1.18f)

        val exTrPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sans; textSize = w * 0.033f; color = 0xB3FFFFFF.toInt()
        }.shade()
        val exTrLayout = if (!showTranslation || word.exampleTr.isBlank()) null
        else layout(word.exampleTr, exTrPaint, contentW, 1.15f)

        // ---- Yükseklik hesapla ----
        val gapS = w * 0.018f
        val gapM = w * 0.035f
        val gapL = w * 0.05f
        var contentH = badgeH + gapL + wordLayout.height + gapS + ipaLayout.height + gapM +
            4f + gapM + trLayout.height
        if (synLayout != null) contentH += gapS + synLayout.height
        if (exLayout != null) contentH += gapL + exLayout.height
        if (exTrLayout != null) contentH += gapS + exTrLayout.height
        val cardH = contentH + 2 * inner

        val top = when (position) {
            0 -> h * 0.19f
            2 -> h * 0.86f - cardH
            else -> (h - cardH) / 2f + h * 0.04f
        }.coerceIn(h * 0.06f, maxOf(h * 0.06f, h * 0.94f - cardH))
        val card = RectF(pad, top, pad + cardW, top + cardH)
        val radius = w * 0.055f

        // ---- Buzlu cam kart ----
        // Buzlu cam için gölgesiz arka planın kopyası
        val backdrop = out.copy(Bitmap.Config.ARGB_8888, false)
        if (opacity >= 25) drawShadow(canvas, card, radius, w)
        drawFrostedCard(canvas, backdrop, card, radius, opacity)
        backdrop.recycle()
        drawGlassBorder(canvas, card, radius, w)

        // ---- İçerik ----
        val x = card.left + inner
        var y = card.top + inner

        // Rozetler: sıklık + kategori, sağda marka
        var bx = x
        val dots = "●".repeat(word.frequency.coerceIn(1, 3)) + "○".repeat(3 - word.frequency.coerceIn(1, 3))
        bx += drawBadge(canvas, "$dots  ${frequencyLabel(word.frequency).uppercase(TR)}", bx, y, badgeH, badgePaint,
            fill = theme.accent, textColor = 0xFF1A1A1A.toInt()) + w * 0.02f
        drawBadge(canvas, word.category.label.uppercase(TR), bx, y, badgeH, badgePaint,
            fill = 0x33FFFFFF, textColor = Color.WHITE)
        val brandPaint = TextPaint(badgePaint).apply { color = 0x99FFFFFF.toInt(); textSize = w * 0.027f }
        val brand = cornerText ?: "LexiWall"
        canvas.drawText(brand, card.right - inner - brandPaint.measureText(brand),
            y + badgeH / 2 - (brandPaint.descent() + brandPaint.ascent()) / 2, brandPaint)
        y += badgeH + gapL

        y = drawLayout(canvas, wordLayout, x, y) + gapS
        y = drawLayout(canvas, ipaLayout, x, y) + gapM

        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent }
        canvas.drawRoundRect(RectF(x, y, x + w * 0.12f, y + 4f * w / 1080f + 2f), 4f, 4f, line)
        y += 4f + gapM

        y = drawLayout(canvas, trLayout, x, y)
        if (synLayout != null) y = drawLayout(canvas, synLayout, x, y + gapS)
        if (exLayout != null) y = drawLayout(canvas, exLayout, x, y + gapL)
        if (exTrLayout != null) y = drawLayout(canvas, exTrLayout, x, y + gapS)

        // ---- Künye ----
        if (credit.isNotBlank()) {
            val cp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = sans; textSize = w * 0.022f; color = 0x99FFFFFF.toInt()
                setShadowLayer(4f, 0f, 1f, 0x80000000.toInt())
            }
            val text = TextUtils.ellipsize(credit, cp, cardW - 2 * inner, TextUtils.TruncateAt.END).toString()
            canvas.drawText(text, card.left + inner, card.bottom + w * 0.04f, cp)
        }
        return out
    }

    private val TR = java.util.Locale("tr", "TR")

    private fun layout(text: CharSequence, paint: TextPaint, width: Int, spacing: Float = 1f): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, spacing)
            .setIncludePad(false)
            .build()

    private fun drawLayout(canvas: Canvas, l: StaticLayout, x: Float, y: Float): Float {
        canvas.save()
        canvas.translate(x, y)
        l.draw(canvas)
        canvas.restore()
        return y + l.height
    }

    private fun drawBadge(
        canvas: Canvas, text: String, x: Float, y: Float, h: Float, paint: TextPaint, fill: Int, textColor: Int,
    ): Float {
        val padX = h * 0.55f
        val tw = paint.measureText(text)
        val r = RectF(x, y, x + tw + 2 * padX, y + h)
        canvas.drawRoundRect(r, h / 2, h / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill })
        val p = TextPaint(paint).apply { color = textColor }
        canvas.drawText(text, x + padX, y + h / 2 - (p.descent() + p.ascent()) / 2, p)
        return r.width()
    }

    /** Örnek cümlede kelimeyi (çekimli halleri dahil) vurgular. */
    fun highlight(sentence: String, word: String, color: Int): CharSequence {
        val s = SpannableString(sentence)
        val tokens = word.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return s
        // Çok kelimeli ifadelerde (phrasal verb) fiil düzensiz çekilebilir (come -> came),
        // bu yüzden ilk kelimeyi serbest bırakıp kalan parçaları arıyoruz.
        val pattern = if (tokens.size == 1) stem(tokens[0]) + "\\w*"
        else "\\w+\\s+(?:(?:it|them|him|her|this|that|me|us)\\s+)?" + tokens.drop(1).joinToString("\\s+") { Regex.escape(it) } + "\\w*"
        val m0 = if (tokens.size > 1) Regex("(?i)\\b" + stem(tokens[0]) + "\\w*\\s+(?:(?:it|them|him|her|this|that|me|us)\\s+)?" +
            tokens.drop(1).joinToString("\\s+") { Regex.escape(it) } + "\\w*").find(sentence) else null
        val regex = Regex("(?i)\\b$pattern")
        val m = m0 ?: regex.find(sentence) ?: return s
        val start = m.range.first
        val end = m.range.last + 1
        s.setSpan(ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(StyleSpan(Typeface.BOLD_ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return s
    }

    private fun stem(t: String): String {
        val clean = Regex.escape(t.trim('(', ')', ',', '.'))
        if (t.length <= 3) return clean
        val base = when {
            t.endsWith("y") -> t.dropLast(1)
            t.endsWith("e") -> t.dropLast(1)
            else -> t
        }
        return Regex.escape(base)
    }

    private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, w: Int, h: Int) {
        val scale = maxOf(w.toFloat() / bmp.width, h.toFloat() / bmp.height)
        val srcW = (w / scale).toInt().coerceAtMost(bmp.width)
        val srcH = (h / scale).toInt().coerceAtMost(bmp.height)
        val left = (bmp.width - srcW) / 2
        // Dikeyde biraz üstten kırp: fotoğrafların konusu çoğunlukla ortada/üstte.
        val topOff = ((bmp.height - srcH) * 0.4f).toInt()
        val src = Rect(left, topOff, left + srcW, topOff + srcH)
        canvas.drawBitmap(bmp, src, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    private fun drawFallbackBackground(canvas: Canvas, style: Style, w: Int, h: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), style.bgTop, style.bgBottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        // Yumuşak ışık lekeleri
        fun glow(cx: Float, cy: Float, r: Float, c: Int) {
            val g = Paint(Paint.ANTI_ALIAS_FLAG)
            g.shader = RadialGradient(cx, cy, r, c, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, r, g)
        }
        glow(w * 0.85f, h * 0.15f, w * 0.9f, (style.accent and 0x00FFFFFF) or 0x40000000)
        glow(w * 0.1f, h * 0.85f, w * 0.8f, 0x30FFFFFF)
        glow(w * 0.3f, h * 0.45f, w * 0.5f, (style.accent and 0x00FFFFFF) or 0x18000000)
    }

    /** Kartın altına yumuşak, kayık bir gölge çizer: kart arka plandan "kalkmış" görünür. */
    private fun drawShadow(canvas: Canvas, card: RectF, radius: Float, w: Int) {
        val blur = w * 0.06f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99000000.toInt()
            maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        }
        val shadow = RectF(card).apply { offset(0f, w * 0.03f); inset(w * 0.01f, 0f) }
        canvas.drawRoundRect(shadow, radius, radius, p)
        val near = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x55000000
            maskFilter = BlurMaskFilter(w * 0.015f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(RectF(card).apply { offset(0f, w * 0.008f) }, radius, radius, near)
    }

    private fun drawFrostedCard(canvas: Canvas, base: Bitmap, card: RectF, radius: Float, opacity: Int) {
        val r = Rect(card.left.toInt(), card.top.toInt(), card.right.toInt(), card.bottom.toInt())
        r.intersect(0, 0, base.width, base.height)
        val path = Path().apply { addRoundRect(card, radius, radius, Path.Direction.CW) }
        if (r.width() > 8 && r.height() > 8) {
            val region = Bitmap.createBitmap(base, r.left, r.top, r.width(), r.height())
            // Kademeli küçült-büyüt: yumuşak bir bulanıklık (buzlu cam) efekti
            var cur = region
            val steps = intArrayOf(3, 6, 12, 24, 40)
            val small = ArrayList<Bitmap>()
            for (d in steps) {
                val b = Bitmap.createScaledBitmap(cur, maxOf(1, r.width() / d), maxOf(1, r.height() / d), true)
                small += b; cur = b
            }
            for (d in steps.reversed().drop(1)) {
                val b = Bitmap.createScaledBitmap(cur, maxOf(1, r.width() / d), maxOf(1, r.height() / d), true)
                small += b; cur = b
            }
            canvas.save()
            canvas.clipPath(path)
            // Saydamlık düştükçe bulanıklık azalır, fotoğraf kartın içinden görünür.
            val blurAlpha = (255 * opacity / 60).coerceIn(0, 255)
            canvas.drawBitmap(cur, null, r, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = blurAlpha })
            canvas.restore()
            region.recycle(); small.forEach { it.recycle() }
        }
        val tint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (((0xCC * opacity / 100) shl 24) or 0x101522) }
        canvas.drawRoundRect(card, radius, radius, tint)
        // Cam parlaklığı: üstten aşağı hafif beyaz ışık
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(card.left, card.top, card.left + card.width() * 0.35f, card.top + card.height() * 0.6f,
                0x26FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(card, radius, radius, sheen)
    }

    /** Üst kenarda parlak, alta doğru sönen ince bir kenarlık. */
    private fun drawGlassBorder(canvas: Canvas, card: RectF, radius: Float, w: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = w * 0.003f
            shader = LinearGradient(0f, card.top, 0f, card.bottom,
                intArrayOf(0x80FFFFFF.toInt(), 0x22FFFFFF, 0x14FFFFFF), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        }
        val half = p.strokeWidth / 2
        canvas.drawRoundRect(RectF(card).apply { inset(half, half) }, radius, radius, p)
    }
}
