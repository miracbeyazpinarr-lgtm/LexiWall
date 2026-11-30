package com.lexiwall

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Kilit ekranının önünde duran tam ekran kelime kartı.
 * Sola kaydır: sonraki kelime · Sağa kaydır: önceki · Yukarı kaydır: kapat · Karta dokun: uygulamayı aç
 */
class LockCardActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var prefs: Prefs
    private lateinit var image: ImageView
    private lateinit var counter: TextView
    private var photo: Bitmap? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var changed = false
    private var unlockReceiver: BroadcastReceiver? = null
    private var busy = false
    private var w = 1080
    private var h = 2400

    companion object {
        private val worker = Executors.newSingleThreadExecutor()
    }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        prefs = Prefs(this)
        val size = WallpaperUpdater.screenSize(this, prefs)
        w = size.first; h = size.second
        photo = WallpaperUpdater.cachedPhoto(this)
        setContentView(buildUi())
        hideBars()
        tts = TextToSpeech(this, this)
        listenForUnlock()

        val word = WordRepository.byId(this, prefs.currentWordId) ?: WallpaperUpdater.stepNext(this, prefs)
        renderInto(word, direction = 0)
    }

    private fun hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        window.statusBarColor = 0
        window.navigationBarColor = 0
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildUi(): View {
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        root.addView(image, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Saat ve tarih
        if (prefs.lockShowClock) {
            val clockBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(24f).toInt(), dp(56f).toInt(), dp(24f).toInt(), 0)
            }
            val centered = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { gravity = Gravity.CENTER_HORIZONTAL }
            clockBox.addView(TextClock(this).apply {
                format24Hour = "HH:mm"; format12Hour = "HH:mm"
                gravity = Gravity.CENTER
                includeFontPadding = false
                textSize = 60f
                setTextColor(0xFFFFFFFF.toInt())
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                setShadowLayer(12f, 0f, 2f, 0x80000000.toInt())
            }, LinearLayout.LayoutParams(centered))
            clockBox.addView(TextClock(this).apply {
                format24Hour = "d MMMM EEEE"; format12Hour = "d MMMM EEEE"
                textLocale = Locale("tr", "TR")
                gravity = Gravity.CENTER
                textSize = 16f
                setTextColor(0xE6FFFFFF.toInt())
                setShadowLayer(8f, 0f, 1f, 0x80000000.toInt())
            }, LinearLayout.LayoutParams(centered))
            root.addView(clockBox, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        }

        // Alt çubuk: ipuçları ve düğmeler
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20f).toInt(), 0, dp(20f).toInt(), dp(34f).toInt())
        }
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        buttons.addView(pill("🔊  Dinle") { speak() })
        buttons.addView(View(this), LinearLayout.LayoutParams(dp(12f).toInt(), 1))
        buttons.addView(pill("✓  Biliyorum") { know() })
        bottom.addView(buttons)
        counter = TextView(this).apply {
            textSize = 12.5f
            setTextColor(0xCCFFFFFF.toInt())
            gravity = Gravity.CENTER
            setShadowLayer(6f, 0f, 1f, 0x99000000.toInt())
            setPadding(0, dp(14f).toInt(), 0, 0)
            text = listOfNotNull(Progress.countdownText(prefs)?.let { "⏳ $it" },
                "‹ önceki   ·   sonraki ›   ·   ↑ kilidi aç   ·   dokun: çalış").joinToString("\n")
        }
        bottom.addView(counter)
        root.addView(bottom, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean { openApp(); return true }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                val dx = e2.x - (e1?.x ?: e2.x)
                val dy = e2.y - (e1?.y ?: e2.y)
                if (abs(dx) > abs(dy) && abs(dx) > dp(50f)) {
                    if (dx < 0) next() else previous()
                    return true
                }
                if (dy < -dp(80f) && abs(dy) > abs(dx)) { unlock(); return true }
                return false
            }
        })
        image.setOnTouchListener { _, ev -> detector.onTouchEvent(ev) }
        return root
    }

    private fun pill(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 15f
        setTextColor(0xFFFFFFFF.toInt())
        setPadding(dp(20f).toInt(), dp(10f).toInt(), dp(20f).toInt(), dp(10f).toInt())
        background = GradientDrawable().apply {
            cornerRadius = dp(24f); setColor(0x40FFFFFF); setStroke(dp(1f).toInt(), 0x40FFFFFF)
        }
        setOnClickListener { onClick() }
    }

    private fun renderInto(word: Word, direction: Int) {
        busy = true
        val position = 1
        worker.execute {
            // Kelimenin kendi fotoğrafı önceden indirildiyse onu kullan; yoksa bir öncekiyle devam et.
            PhotoCache.load(this, word.id)?.bitmap?.let { photo = it }
            val bmp = runCatching {
                WallpaperRenderer.render(word, photo, "", w, h, position, prefs.showTranslation,
                    Progress.countdownText(prefs), prefs.cardOpacity)
            }.getOrNull()
            runOnUiThread {
                if (isDestroyed || bmp == null) { busy = false; return@runOnUiThread }
                swapImage(bmp, direction)
                runCatching { CardNotifier.show(applicationContext, word) }
                PhotoCache.prefetch(this)
            }
        }
    }

    private fun swapImage(bmp: Bitmap, direction: Int) {
        if (direction == 0) {
            image.setImageBitmap(bmp); busy = false; return
        }
        val dist = image.width.toFloat() * if (direction > 0) -1 else 1
        image.animate().translationX(dist).alpha(0f).setDuration(160).setListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                image.setImageBitmap(bmp)
                image.translationX = -dist
                image.animate().translationX(0f).alpha(1f).setDuration(200).setListener(null).start()
                busy = false
            }
        }).start()
    }

    private fun next() {
        if (busy) return
        changed = true
        val word = WallpaperUpdater.stepNext(this, prefs)
        renderInto(word, direction = 1)
    }

    private fun previous() {
        if (busy) return
        val word = WallpaperUpdater.stepPrevious(this, prefs) ?: return
        changed = true
        renderInto(word, direction = -1)
    }

    private fun know() {
        if (prefs.currentWordId >= 0) WordPicker.markKnown(prefs, prefs.currentWordId)
        next()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val r = tts?.setLanguage(Locale.US) ?: TextToSpeech.LANG_NOT_SUPPORTED
            ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun speak() {
        val word = WordRepository.byId(this, prefs.currentWordId) ?: return
        if (!ttsReady) return
        tts?.setSpeechRate(prefs.speechRate)
        tts?.speak(word.word, TextToSpeech.QUEUE_FLUSH, null, "w")
        if (word.example.isNotBlank()) {
            tts?.playSilentUtterance(400, TextToSpeech.QUEUE_ADD, "p")
            tts?.speak(word.example, TextToSpeech.QUEUE_ADD, null, "e")
        }
    }

    private fun openApp() {
        val km = getSystemService(KeyguardManager::class.java)
        val go = {
            startActivity(Intent(this, StudyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("wordId", prefs.currentWordId))
            close()
        }
        if (km != null && km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { go() }
            })
        } else {
            go()
        }
    }

    /**
     * Yukarı kaydırınca sistem kilit ekranına düşmeden doğrudan kilit açmayı iste
     * (parmak izi / şifre ekranı). Kilit yoksa ya da açılınca kart kapanır.
     */
    private fun unlock() {
        val km = getSystemService(KeyguardManager::class.java)
        if (km == null || !km.isKeyguardLocked) { close(); return }
        km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { if (!isFinishing) close() }
        })
    }

    private fun close() {
        if (changed) {
            val app = applicationContext
            worker.execute { runCatching { WallpaperUpdater.applyCurrent(app) } }
            changed = false
        }
        finish()
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { close() }

    /** Parmak izi / yüz / şifreyle kilit açılınca kartı kapat, doğrudan ana ekran gelsin. */
    private fun listenForUnlock() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (!isFinishing) close()
            }
        }
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, filter, Context.RECEIVER_EXPORTED)
        else registerReceiver(r, filter)
        unlockReceiver = r
    }

    override fun onDestroy() {
        unlockReceiver?.let { runCatching { unregisterReceiver(it) } }
        tts?.shutdown()
        super.onDestroy()
    }
}
