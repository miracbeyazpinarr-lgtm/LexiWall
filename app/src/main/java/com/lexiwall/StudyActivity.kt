package com.lexiwall

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/**
 * Karta dokununca açılan çalışma ekranı:
 * kelime detayı + sesli okunuş, Biliyorum / Zorlandım, 5 soruluk mini test, seri ve sınav geri sayımı.
 */
class StudyActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var prefs: Prefs
    private lateinit var content: LinearLayout
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val bg = 0xFF0E1320.toInt()
    private val cardBg = 0xFF182033.toInt()
    private val accent = 0xFFFFC857.toInt()
    private val textMain = 0xFFF2F4F8.toInt()
    private val textDim = 0xFF9AA4B8.toInt()
    private val good = 0xFF5BD69A.toInt()
    private val bad = 0xFFFF6B6B.toInt()

    // Mini test durumu
    private var quiz: List<Word> = emptyList()
    private var qIndex = 0
    private var score = 0
    private val missed = ArrayList<Word>()

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        Progress.touch(prefs, countWord = false)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val scroll = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(24f), dp(18f), dp(36f))
        }
        scroll.addView(content)
        setContentView(scroll)
        tts = TextToSpeech(this, this)
        if (intent.getBooleanExtra("quiz", false)) startQuiz() else showWord()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val r = tts?.setLanguage(Locale.US) ?: TextToSpeech.LANG_NOT_SUPPORTED
            ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    private fun say(text: String) {
        if (!ttsReady) { toast("Telefonda İngilizce ses paketi bulunamadı"); return }
        tts?.setSpeechRate(prefs.speechRate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, text.hashCode().toString())
    }

    // ---------------- Yardımcılar ----------------

    private fun tv(s: CharSequence, size: Float, color: Int = textMain, bold: Boolean = false, serif: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(color)
            typeface = when {
                serif && bold -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                serif -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                bold -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                else -> Typeface.DEFAULT
            }
        }

    private fun round(color: Int, r: Float = 18f) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

    private fun btn(label: String, primary: Boolean = false, color: Int? = null, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 15f
        setTextColor(if (primary) 0xFF1A1A1A.toInt() else textMain)
        background = round(color ?: if (primary) accent else 0xFF26304A.toInt(), 14f)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = round(cardBg, 22f)
        setPadding(dp(20f), dp(18f), dp(20f), dp(18f))
    }

    private fun gap(h: Float) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }

    private fun full(h: Float = 50f) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(h))

    private fun statsRow() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun chip(t: String, c: Int) = tv(t, 13f, c, bold = true).apply {
            background = round(0x1FFFFFFF, 20f); setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
        }
        Progress.countdownText(prefs)?.let { row.addView(chip("⏳ $it", accent)); row.addView(View(this), LinearLayout.LayoutParams(dp(8f), 1)) }
        val st = Progress.streak(prefs)
        if (st > 0) { row.addView(chip("🔥 $st gün seri", 0xFFFF9F5A.toInt())); row.addView(View(this), LinearLayout.LayoutParams(dp(8f), 1)) }
        row.addView(chip("Bugün ${Progress.todayCount(prefs)} kelime", textDim))
        val sv = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
        content.addView(sv)
        content.addView(gap(16f))
    }

    // ---------------- Kelime detayı ----------------

    private fun showWord() {
        content.removeAllViews()
        statsRow()
        val id = intent.getIntExtra("wordId", prefs.currentWordId)
        val word = WordRepository.byId(this, id) ?: WordRepository.byId(this, prefs.currentWordId)
        if (word == null) { startQuiz(); return }
        val wAccent = WallpaperRenderer.styleFor(word.category).accent

        val c = card()
        c.addView(tv("${word.category.label.uppercase(Locale("tr"))}  ·  ${frequencyLabel(word.frequency).uppercase(Locale("tr"))}", 12f, wAccent, bold = true).apply { letterSpacing = 0.08f })
        c.addView(gap(8f))
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(tv(word.word, 36f, textMain, bold = true, serif = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(btn("🔊", color = 0xFF26304A.toInt()) { say(word.word) }, LinearLayout.LayoutParams(dp(56f), dp(48f)))
        c.addView(head)
        c.addView(tv(listOf(word.ipa, word.pos).filter { it.isNotBlank() }.joinToString("   ·   "), 15f, textDim))
        c.addView(gap(14f))
        c.addView(tv(word.tr, 22f, textMain, bold = true))
        if (word.synonyms.isNotEmpty()) {
            c.addView(gap(6f))
            c.addView(tv("≈ " + word.synonyms.joinToString("  ·  "), 15f, wAccent))
        }
        if (word.example.isNotBlank()) {
            c.addView(gap(16f))
            c.addView(tv(WallpaperRenderer.highlight("“${word.example}”", word.word, wAccent), 17f, textMain, serif = true))
            if (word.exampleTr.isNotBlank()) { c.addView(gap(4f)); c.addView(tv(word.exampleTr, 14f, textDim)) }
            c.addView(gap(10f))
            c.addView(btn("🔊  Cümleyi dinle") { say(word.example) }, full(44f))
        }
        content.addView(c)
        content.addView(gap(14f))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("✓  Biliyorum", color = 0xFF1F4D3A.toInt()) {
            WordPicker.markKnown(prefs, word.id); toast("Harika! Bu kelime artık gösterilmeyecek."); nextWord()
        }, LinearLayout.LayoutParams(0, dp(50f), 1f).apply { marginEnd = dp(6f) })
        row.addView(btn("↻  Zorlandım", color = 0xFF4D2A2A.toInt()) {
            WordPicker.repeatSoon(prefs, word.id, after = 3); toast("Bu kelime yakında tekrar gelecek."); nextWord()
        }, LinearLayout.LayoutParams(0, dp(50f), 1f).apply { marginStart = dp(6f) })
        content.addView(row)
        content.addView(gap(10f))
        content.addView(btn("Sonraki kelime  ▶") { nextWord() }, full())
        content.addView(gap(22f))

        val q = card()
        q.addView(tv("Mini test", 18f, textMain, bold = true))
        q.addView(tv("Son gördüğün kelimelerden 5 soru. Bilemediklerin daha sık karşına çıkar." +
            if (prefs.quizBest > 0) "\nEn iyi skorun: ${prefs.quizBest}/5" else "", 13.5f, textDim))
        q.addView(gap(10f))
        q.addView(btn("Teste başla", primary = true) { startQuiz() }, full())
        content.addView(q)
    }

    private fun nextWord() {
        val w = WallpaperUpdater.stepNext(this, prefs)
        intent.putExtra("wordId", w.id)
        Thread { runCatching { WallpaperUpdater.applyCurrent(applicationContext) } }.start()
        showWord()
    }

    // ---------------- Mini test ----------------

    private fun startQuiz() {
        val all = WordRepository.all(this)
        val recent = prefs.history.takeLast(40).mapNotNull { WordRepository.byId(this, it) }.distinctBy { it.id }
        val pool = (recent + WordPicker.eligible(this, prefs).shuffled().take(20)).distinctBy { it.id }
        quiz = pool.shuffled().take(5)
        if (quiz.size < 2) quiz = all.shuffled().take(5)
        qIndex = 0; score = 0; missed.clear()
        showQuestion()
    }

    private fun showQuestion() {
        content.removeAllViews()
        if (qIndex >= quiz.size) { showResult(); return }
        val word = quiz[qIndex]
        val all = WordRepository.all(this)
        // Yarı sorular İngilizce→Türkçe, yarısı Türkçe→İngilizce
        val reverse = qIndex % 2 == 1
        val distractors = all.filter { it.id != word.id && it.tr != word.tr }
            .sortedBy { if (it.category == word.category) 0 else 1 }.take(40).shuffled().take(3)
        val options = (distractors + word).shuffled()

        content.addView(tv("Soru ${qIndex + 1} / ${quiz.size}", 13f, accent, bold = true))
        content.addView(gap(10f))
        val c = card()
        if (!reverse) {
            c.addView(tv(word.word, 32f, textMain, bold = true, serif = true))
            c.addView(tv(word.ipa, 14f, textDim))
            c.addView(gap(6f))
            c.addView(tv("Türkçe anlamı hangisi?", 15f, textDim))
        } else {
            c.addView(tv(word.tr, 24f, textMain, bold = true))
            c.addView(gap(6f))
            c.addView(tv("İngilizcesi hangisi?", 15f, textDim))
        }
        content.addView(c)
        content.addView(gap(14f))

        val buttons = ArrayList<Button>()
        for (o in options) {
            val b = btn(if (reverse) o.word else o.tr) {}
            b.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            b.setPadding(dp(18f), 0, dp(18f), 0)
            buttons += b
            content.addView(b, full(54f).apply { bottomMargin = dp(10f) })
        }
        for ((i, b) in buttons.withIndex()) {
            val o = options[i]
            b.setOnClickListener {
                buttons.forEach { it.isEnabled = false }
                val right = o.id == word.id
                if (right) score++ else { missed += word; WordPicker.repeatSoon(prefs, word.id, after = 2) }
                b.background = round(if (right) good else bad, 14f)
                if (!right) buttons[options.indexOf(word)].background = round(good, 14f)
                if (!reverse) say(word.word)
                content.postDelayed({ qIndex++; showQuestion() }, if (right) 700 else 1600)
            }
        }
    }

    private fun showResult() {
        content.removeAllViews()
        statsRow()
        if (score > prefs.quizBest) prefs.quizBest = score
        val c = card()
        c.addView(tv("$score / ${quiz.size}", 44f, if (score >= quiz.size - 1) good else accent, bold = true, serif = true))
        c.addView(tv(when {
            score == quiz.size -> "Kusursuz! 🎉"
            score >= quiz.size - 1 -> "Çok iyi gidiyorsun!"
            score >= quiz.size / 2 -> "Fena değil, tekrarla daha da iyi olacak."
            else -> "Bu kelimeler yakında tekrar karşına çıkacak."
        }, 16f, textMain))
        if (missed.isNotEmpty()) {
            c.addView(gap(14f))
            c.addView(tv("Tekrar edilecekler:", 14f, textDim, bold = true))
            for (m in missed) c.addView(tv("• ${m.word} — ${m.tr}", 15f, textMain))
        }
        content.addView(c)
        content.addView(gap(14f))
        content.addView(btn("Yeni test", primary = true) { startQuiz() }, full())
        content.addView(gap(10f))
        content.addView(btn("Kelimeye dön") { showWord() }, full())
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
