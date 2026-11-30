package com.lexiwall

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.text.format.DateUtils
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var preview: ImageView
    private lateinit var wordInfo: TextView
    private lateinit var status: TextView
    private lateinit var stats: TextView
    private lateinit var nextBtn: Button
    private lateinit var prevBtn: Button
    private var busy = false

    private val bg = 0xFF0E1320.toInt()
    private val cardBg = 0xFF182033.toInt()
    private val accent = 0xFFFFC857.toInt()
    private val textMain = 0xFFF2F4F8.toInt()
    private val textDim = 0xFF9AA4B8.toInt()

    companion object {
        private val executor = Executors.newSingleThreadExecutor()
        val OPACITIES = intArrayOf(90, 70, 50, 30, 15)
        val OPACITY_LABELS = arrayOf("Koyu", "Buzlu cam", "Yarı saydam", "Saydam", "Çok saydam")
        val SPEECH_RATES = floatArrayOf(0.55f, 0.75f, 0.9f, 1.0f, 1.2f)
        val SPEECH_LABELS = arrayOf("Çok yavaş", "Yavaş", "Biraz yavaş", "Normal", "Hızlı")
        private val INTERVALS = intArrayOf(15, 30, 60, 120, 180, 360, 720, 1440)
        private val INTERVAL_LABELS = arrayOf(
            "15 dakikada bir", "30 dakikada bir", "Saatte bir", "2 saatte bir",
            "3 saatte bir", "6 saatte bir", "12 saatte bir", "Günde bir",
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        rememberScreenSize()
        window.statusBarColor = bg
        window.navigationBarColor = bg
        setContentView(buildUi())
        Scheduler.apply(this)
        CardNotifier.ensureChannel(this)
        if (prefs.lockCard && !CardNotifier.canPost(this) && Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 42)
        }
        if (prefs.currentWordId < 0) changeNow()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        showCurrentCard()
    }

    private fun showCurrentCard() {
        WordRepository.byId(this, prefs.currentWordId)?.let { runCatching { CardNotifier.show(this, it) } }
    }

    override fun onResume() {
        super.onResume()
        LockService.sync(this)
        PhotoCache.prefetch(this)
        refresh()
    }

    @Suppress("DEPRECATION")
    private fun rememberScreenSize() {
        val m = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(m)
        val w = minOf(m.widthPixels, m.heightPixels)
        val h = maxOf(m.widthPixels, m.heightPixels)
        if (w > 0 && h > 0) {
            prefs.screenWidth = w
            prefs.screenHeight = h
        }
    }

    // ---------------- UI ----------------

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private fun text(s: String, size: Float, color: Int = textMain, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun roundBg(color: Int, radius: Float = 18f) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }

    private fun button(label: String, primary: Boolean, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 15f
        setTextColor(if (primary) 0xFF1A1A1A.toInt() else textMain)
        background = roundBg(if (primary) accent else 0xFF26304A.toInt(), 14f)
        stateListAnimator = null
        setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
        setOnClickListener { onClick() }
    }

    private fun section(title: String, parent: LinearLayout): LinearLayout {
        parent.addView(text(title, 13f, accent, bold = true).apply {
            letterSpacing = 0.08f
            setPadding(dp(4f), dp(22f), 0, dp(8f))
        })
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardBg)
            setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
        }
        parent.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return box
    }

    private fun row(label: String, sub: String?, control: View, parent: LinearLayout) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8f), 0, dp(8f))
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(label, 15.5f))
        if (sub != null) texts.addView(text(sub, 12.5f, textDim))
        r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(control)
        parent.addView(r)
    }

    private fun spinner(items: Array<String>, selected: Int, onSelect: (Int) -> Unit): Spinner {
        val sp = Spinner(this)
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply { setTextColor(accent); textSize = 14f }
        }
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        sp.adapter = adapter
        sp.setSelection(selected, false)
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) = onSelect(pos)
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        return sp
    }

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private fun switch(checked: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        isChecked = checked
        setOnCheckedChangeListener { _, v -> onChange(v) }
    }

    private fun buildUi(): View {
        val scroll = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(28f), dp(18f), dp(36f))
        }
        scroll.addView(root)

        root.addView(text("LexiWall", 30f, textMain, bold = true).apply {
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        })
        root.addView(text("Duvar kağıdından İngilizce · YDS + YÖKDİL Fen", 14f, textDim).apply {
            setPadding(0, dp(2f), 0, dp(16f))
        })

        // Önizleme
        val previewBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = roundBg(cardBg, 22f)
            clipToOutline = true
        }
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                val dx = e2.x - (e1?.x ?: e2.x)
                if (kotlin.math.abs(dx) < dp(60f) || kotlin.math.abs(vx) < kotlin.math.abs(vy)) return false
                if (dx < 0) changeNow() else goBack()
                return true
            }
        })
        @SuppressLint("ClickableViewAccessibility")
        preview.setOnTouchListener { _, ev -> detector.onTouchEvent(ev) }
        val ph = (resources.displayMetrics.heightPixels * 0.55f).toInt()
        previewBox.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ph))
        root.addView(previewBox)

        wordInfo = text("", 14f, textDim).apply { setPadding(dp(4f), dp(10f), dp(4f), 0); gravity = Gravity.CENTER }
        root.addView(wordInfo)
        status = text("", 12.5f, textDim).apply { gravity = Gravity.CENTER; setPadding(0, dp(4f), 0, dp(10f)) }
        root.addView(status)

        root.addView(text("Önizlemeyi sola kaydır: sonraki kelime · sağa kaydır: önceki kelime", 12f, textDim).apply {
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(8f))
        })
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        prevBtn = button("◀  Önceki", false) { goBack() }
        nextBtn = button("Sonraki kelime  ▶", true) { changeNow() }
        nav.addView(prevBtn, LinearLayout.LayoutParams(0, dp(52f), 1f).apply { marginEnd = dp(6f) })
        nav.addView(nextBtn, LinearLayout.LayoutParams(0, dp(52f), 1.6f).apply { marginStart = dp(6f) })
        root.addView(nav)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10f), 0, 0) }
        val knowBtn = button("✓  Biliyorum", false) {
            val id = prefs.currentWordId
            if (id >= 0) {
                WordPicker.markKnown(prefs, id)
                toast("Harika! Bu kelime artık gösterilmeyecek.")
                changeNow()
            }
        }
        val againBtn = button("↻  Tekrar göster", false) {
            val id = prefs.currentWordId
            if (id >= 0) {
                WordPicker.repeatSoon(prefs, id)
                toast("Bu kelime birkaç kelime sonra yeniden gelecek.")
            }
        }
        actions.addView(knowBtn, LinearLayout.LayoutParams(0, dp(48f), 1f).apply { marginEnd = dp(6f) })
        actions.addView(againBtn, LinearLayout.LayoutParams(0, dp(48f), 1f).apply { marginStart = dp(6f) })
        root.addView(actions)

        val study = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10f), 0, 0) }
        study.addView(button("📖  Kelimeyi çalış", false) {
            startActivity(Intent(this, StudyActivity::class.java).putExtra("wordId", prefs.currentWordId))
        }, LinearLayout.LayoutParams(0, dp(48f), 1f).apply { marginEnd = dp(6f) })
        study.addView(button("🎯  Mini test", false) {
            startActivity(Intent(this, StudyActivity::class.java).putExtra("quiz", true))
        }, LinearLayout.LayoutParams(0, dp(48f), 1f).apply { marginStart = dp(6f) })
        root.addView(study)

        // Sınav
        val exam = section("SINAV", root)
        val examLabel = text("", 15.5f)
        fun updateExamLabel() {
            examLabel.text = Progress.countdownText(prefs) ?: "Sınav tarihi seçilmedi"
        }
        updateExamLabel()
        exam.addView(examLabel.apply { setPadding(0, dp(8f), 0, dp(4f)) })
        val examNames = arrayOf("YDS", "YÖKDİL", "YDS / YÖKDİL")
        row("Sınav", null, spinner(examNames, examNames.indexOf(prefs.examName).coerceAtLeast(0)) {
            prefs.examName = examNames[it]; updateExamLabel()
        }, exam)
        exam.addView(button("Sınav tarihini seç", false) {
            val c = java.util.Calendar.getInstance()
            if (prefs.examDate > 0) c.timeInMillis = prefs.examDate
            android.app.DatePickerDialog(this, { _, y, m, d ->
                val sel = java.util.Calendar.getInstance().apply { set(y, m, d, 9, 0, 0); set(java.util.Calendar.MILLISECOND, 0) }
                prefs.examDate = sel.timeInMillis
                updateExamLabel()
            }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).show()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f)).apply { bottomMargin = dp(8f) })

        // Otomatik değişim
        val auto = section("OTOMATİK DEĞİŞİM", root)
        row("Otomatik değiştir", "Sen bir şey yapmadan kelime yenilenir", switch(prefs.autoEnabled) {
            prefs.autoEnabled = it; Scheduler.apply(this); refresh()
        }, auto)
        row("Sıklık", null, spinner(INTERVAL_LABELS, INTERVALS.indexOf(prefs.intervalMinutes).coerceAtLeast(0)) {
            prefs.intervalMinutes = INTERVALS[it]; Scheduler.apply(this)
        }, auto)

        // Görünüm
        val look = section("GÖRÜNÜM", root)
        row("Nerede görünsün", null, spinner(arrayOf("Ana + kilit ekranı", "Sadece ana ekran", "Sadece kilit ekranı"), prefs.target) {
            if (prefs.target != it) { prefs.target = it; redraw() }
        }, look)
        row("Yazının yeri", "Saat veya simgelerle çakışırsa değiştir", spinner(arrayOf("Üstte", "Ortada", "Altta"), prefs.position) {
            if (prefs.position != it) { prefs.position = it; redraw() }
        }, look)
        row("Kartın saydamlığı", "Düşük seçersen arkadaki fotoğraf kartın içinden görünür",
            spinner(OPACITY_LABELS, OPACITIES.indexOfFirst { it == prefs.cardOpacity }.let { if (it < 0) 2 else it }) {
                if (prefs.cardOpacity != OPACITIES[it]) { prefs.cardOpacity = OPACITIES[it]; redraw() }
            }, look)
        row("Örnek cümlenin çevirisi", "YDS çeviri soruları için faydalı", switch(prefs.showTranslation) {
            prefs.showTranslation = it; redraw()
        }, look)
        row("Kilit ekranında kelime kartı", "Önceki / Biliyorum / Sonraki düğmeleriyle", switch(prefs.lockCard) {
            prefs.lockCard = it
            if (it && !CardNotifier.canPost(this) && Build.VERSION.SDK_INT >= 33) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 42)
            }
            if (it) showCurrentCard() else CardNotifier.cancel(this)
        }, look)
        row("İnternetten fotoğraf", "Kapalıysa şık renk geçişleri kullanılır", switch(prefs.useOnlineImages) {
            prefs.useOnlineImages = it
        }, look)

        // Kilit ekranı modu
        val lockSec = section("KİLİT EKRANI MODU", root)
        lockSec.addView(text(
            "Ekranı açtığında kilit ekranının önünde tam ekran kelime kartı çıkar. Sola/sağa kaydırarak kelime değiştir, yukarı kaydırarak kapat. Şifren ve parmak izin aynen çalışır.",
            13f, textDim,
        ).apply { setPadding(0, dp(6f), 0, dp(4f)) })
        row("Kilit ekranı modu", null, switch(prefs.lockMode) {
            prefs.lockMode = it
            if (it && !Settings.canDrawOverlays(this)) {
                toast("LexiWall'a 'Diğer uygulamaların üzerinde göster' iznini ver")
                runCatching {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
            }
            if (it && !CardNotifier.canPost(this) && Build.VERSION.SDK_INT >= 33) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 42)
            }
            LockService.sync(this)
        }, lockSec)
        val every = intArrayOf(0, 10, 30, 60)
        row("Ne sıklıkla", null, spinner(arrayOf("Her açılışta", "En fazla 10 dk'da bir", "En fazla 30 dk'da bir", "En fazla saatte bir"),
            every.indexOf(prefs.lockEvery).coerceAtLeast(0)) { prefs.lockEvery = every[it] }, lockSec)
        row("Saati göster", null, switch(prefs.lockShowClock) { prefs.lockShowClock = it }, lockSec)
        row("Sesli okuma hızı", "🔊 Dinle düğmesinin konuşma hızı", spinner(SPEECH_LABELS,
            SPEECH_RATES.indexOfFirst { kotlin.math.abs(it - prefs.speechRate) < 0.01f }.let { if (it < 0) 1 else it }) {
            prefs.speechRate = SPEECH_RATES[it]
        }, lockSec)
        lockSec.addView(button("Şimdi dene", false) {
            startActivity(Intent(this, LockCardActivity::class.java))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f)).apply { bottomMargin = dp(8f) })
        lockSec.addView(text(
            "Xiaomi'de kartın kilit ekranında çıkması için LexiWall izinlerinden şunları aç: 'Kilit ekranında göster', 'Arka planda açılır pencereler', 'Diğer uygulamaların üzerinde göster', 'Otomatik başlatma'.",
            12.5f, textDim,
        ).apply { setPadding(0, dp(4f), 0, dp(4f)) })
        lockSec.addView(button("İzin ayarlarını aç", false) { openPermissionSettings() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f)).apply { bottomMargin = dp(8f) })

        // Kelimeler
        val words = section("KELİMELER", root)
        for (c in Category.entries) {
            val label = when (c) {
                Category.ACADEMIC -> "Akademik kelimeler"
                Category.PHRASAL -> "Phrasal verbler"
                Category.SCIENCE -> "Fen terimleri (YÖKDİL Fen)"
            }
            words.addView(CheckBox(this).apply {
                text = label
                textSize = 15.5f
                setTextColor(textMain)
                buttonTintList = android.content.res.ColorStateList.valueOf(accent)
                isChecked = prefs.isCategoryEnabled(c)
                setPadding(dp(6f), dp(6f), 0, dp(6f))
                setOnCheckedChangeListener { _, v -> prefs.setCategoryEnabled(c, v); prefs.deck = emptyList(); refresh() }
            })
        }
        row("Sınavda çıkma sıklığı", null, spinner(arrayOf("Hepsi", "Sık ve çok sık", "Sadece çok sık"), prefs.minFrequency - 1) {
            if (prefs.minFrequency != it + 1) { prefs.minFrequency = it + 1; prefs.deck = emptyList(); refresh() }
        }, words)
        stats = text("", 13f, textDim).apply { setPadding(0, dp(6f), 0, dp(6f)) }
        words.addView(stats)
        words.addView(button("Bildiğim kelimeleri sıfırla", false) {
            prefs.known = emptySet(); prefs.deck = emptyList(); refresh(); toast("Sıfırlandı")
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f)).apply { bottomMargin = dp(8f) })

        // Gelişmiş
        val adv = section("DAHA İYİ FOTOĞRAFLAR (İSTEĞE BAĞLI)", root)
        adv.addView(text(
            "Varsayılan olarak Openverse'ten Creative Commons lisanslı fotoğraflar gelir. Daha kaliteli fotoğraf için pexels.com/api adresinden ücretsiz bir anahtar alıp buraya yapıştırabilirsin.",
            13f, textDim,
        ).apply { setPadding(0, dp(6f), 0, dp(6f)) })
        val keyInput = EditText(this).apply {
            hint = "Pexels API anahtarı"
            setText(prefs.pexelsKey)
            setTextColor(textMain)
            setHintTextColor(textDim)
            textSize = 14f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            isSingleLine = true
        }
        adv.addView(keyInput)
        adv.addView(button("Anahtarı kaydet", false) {
            if (prefs.pexelsKey != keyInput.text.toString()) PhotoCache.clear(this)
            prefs.pexelsKey = keyInput.text.toString(); toast("Kaydedildi")
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f)).apply { bottomMargin = dp(8f) })

        // Pil
        val battery = section("DÜZENLİ ÇALIŞMASI İÇİN", root)
        battery.addView(text(
            "Bazı telefonlar (Xiaomi, Samsung, Huawei) pil tasarrufu için arka plandaki uygulamaları durdurur. Kelimeler değişmiyorsa LexiWall'u pil kısıtlamasından muaf tut. Xiaomi'de ayrıca: Ayarlar > Uygulamalar > LexiWall > Otomatik başlatma'yı aç, Bildirimler > Kilit ekranı'nda göster'i seç ve Duvar kağıdı karuselini kapat.",
            13f, textDim,
        ).apply { setPadding(0, dp(6f), 0, dp(6f)) })
        battery.addView(button("Pil kısıtlamasını kaldır", false) { askBatteryExemption() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f)).apply { bottomMargin = dp(8f) })

        root.addView(text("Kelime sıklıkları ÖSYM sınavlarındaki genel eğilime göre tahmini etiketlerdir.", 11.5f, textDim).apply {
            setPadding(dp(4f), dp(18f), dp(4f), 0); gravity = Gravity.CENTER
        })
        return scroll
    }

    // ---------------- Eylemler ----------------

    private fun refresh() {
        val f = WallpaperUpdater.previewFile(this)
        if (f.exists()) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
            BitmapFactory.decodeFile(f.path, opts)?.let { preview.setImageBitmap(it) }
        }
        prevBtn.alpha = if (WallpaperUpdater.canGoBack(prefs)) 1f else 0.4f
        val w = WordRepository.byId(this, prefs.currentWordId)
        wordInfo.text = if (w != null) "${w.word}  —  ${w.tr}" else "Henüz kelime gösterilmedi"
        if (!busy) {
            val err = prefs.lastError
            status.text = when {
                err.isNotBlank() -> "Son deneme başarısız oldu: $err"
                prefs.lastChange > 0 -> "Son değişim: " + DateUtils.getRelativeTimeSpanString(prefs.lastChange) +
                    if (prefs.autoEnabled) " · sonraki ~${INTERVAL_LABELS[INTERVALS.indexOf(prefs.intervalMinutes).coerceAtLeast(0)].lowercase()}" else " · otomatik değişim kapalı"
                else -> ""
            }
        }
        val all = WordRepository.all(this)
        val eligible = WordPicker.eligible(this, prefs).size
        stats.text = "Listede ${all.size} kelime var. Seçili filtrelerle $eligible kelime dönüyor, " +
            "${prefs.known.size} tanesini biliyorsun. Şimdiye kadar ${prefs.shownCount} kelime gösterildi."
    }

    private fun changeNow() = runTask("Yeni kelime hazırlanıyor…") { WallpaperUpdater.showNext(applicationContext) }

    private fun goBack() {
        if (!WallpaperUpdater.canGoBack(prefs)) { toast("Daha geride kelime yok"); return }
        runTask("Önceki kelimeye dönülüyor…") { WallpaperUpdater.showPrevious(applicationContext) }
    }

    private fun redraw() = runTask("Duvar kağıdı yeniden çiziliyor…") { WallpaperUpdater.redrawCurrent(applicationContext) }

    private fun runTask(msg: String, block: () -> Unit) {
        if (busy) return
        busy = true
        nextBtn.isEnabled = false
        nextBtn.alpha = 0.6f
        prevBtn.isEnabled = false
        status.text = msg
        executor.execute {
            val err = runCatching(block).exceptionOrNull()
            if (err != null) Prefs(applicationContext).lastError = err.toString()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                busy = false
                nextBtn.isEnabled = true
                nextBtn.alpha = 1f
                prevBtn.isEnabled = true
                if (err != null) toast("Olmadı: ${err.message}")
                refresh()
            }
        }
    }

    private fun openPermissionSettings() {
        // Xiaomi (MIUI/HyperOS) özel izin ekranı; yoksa standart uygulama ayarları
        val miui = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            putExtra("extra_pkgname", packageName)
        }
        val std = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        try { startActivity(miui) } catch (e: Exception) { runCatching { startActivity(std) } }
    }

    @SuppressLint("BatteryLife")
    private fun askBatteryExemption() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && pm.isIgnoringBatteryOptimizations(packageName)) {
            toast("Zaten muaf, sorun yok.")
            return
        }
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

}
