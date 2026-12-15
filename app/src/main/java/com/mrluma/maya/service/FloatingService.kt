package com.mrluma.maya.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mrluma.maya.MainActivity
import com.mrluma.maya.R
import com.mrluma.maya.app
import androidx.datastore.preferences.core.Preferences
import com.mrluma.maya.data.*
import com.mrluma.maya.voice.VoiceManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest

/** Foreground service: floating MAYA bubble, mini assistant panel and Edge Glow. Stop it from the notification or the app. */
class FloatingService : Service() {
    private lateinit var wm: WindowManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var status: TextView? = null
    private var glow: GlowView? = null
    private var bx = 100; private var by = 300
    private var last: Preferences? = null

    companion object { @Volatile var running = false }
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        startFg(); running = true
        if (bubble == null && glow == null) begin()
        return START_STICKY
    }

    private fun startFg() {
        val stop = PendingIntent.getService(this, 1, Intent(this, FloatingService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, "maya_bg").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("MAYA is running").setContentText("Floating assistant is on. Tap Stop to turn it off.")
            .setOngoing(true).setContentIntent(open).addAction(0, "Stop", stop).build()
        val mic = ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val type = when {
            Build.VERSION.SDK_INT >= 34 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or (if (mic) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
            Build.VERSION.SDK_INT >= 30 && mic -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            else -> 0
        }
        try { ServiceCompat.startForeground(this, 4200, n, type) } catch (e: Exception) { stopSelf() }
    }

    private fun begin() {
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val a = app
        scope.launch { a.settings.flow.collectLatest { p -> last = p; applyBubble(p) } }
        scope.launch {
            combine(a.settings.flow, a.voice.state, a.voice.level) { p, s, l -> Triple(p, s, l) }.collect { (p, s, l) ->
                applyGlow(p, s, l)
                status?.text = when (s) { VoiceManager.St.IDLE -> "Idle"; VoiceManager.St.LISTENING -> "Listening… " + a.voice.partial.value
                    VoiceManager.St.THINKING -> "Thinking…"; VoiceManager.St.SPEAKING -> "Speaking…" }
            }
        }
        scope.launch { a.voice.partial.collect { if (a.voice.state.value == VoiceManager.St.LISTENING) status?.text = "Listening… $it" } }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun applyBubble(p: Preferences) {
        bubble?.let { runCatching { wm.removeView(it) } }; bubble = null
        if (!p.gb("float_on", false)) { hidePanel(); return }
        val size = dp((56 * p.gf("float_size", 1f)).toInt())
        val dm = resources.displayMetrics
        bx = ((dm.widthPixels - size) * p.gf("float_x", 0.92f)).toInt(); by = (dm.heightPixels * p.gf("float_y", 0.3f)).toInt()
        val v = TextView(this).apply {
            text = "M"; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 22f * p.gf("float_size", 1f); typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF8B6CFF.toInt(), 0xFF38B6FF.toInt())).apply { shape = GradientDrawable.OVAL; setStroke(dp(2), 0xFFFFFFFF.toInt()) }
            elevation = 12f
        }
        val lp = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; x = bx; y = by }
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> { if (Math.abs(e.rawX - sx) > 12 || Math.abs(e.rawY - sy) > 12) moved = true
                    lp.x = ox + (e.rawX - sx).toInt(); lp.y = oy + (e.rawY - sy).toInt(); bx = lp.x; by = lp.y; runCatching { wm.updateViewLayout(v, lp) }; if (moved) hidePanel() }
                MotionEvent.ACTION_UP -> if (!moved) togglePanel(size)
            }; true
        }
        runCatching { wm.addView(v, lp); bubble = v }
    }

    private fun hidePanel() { panel?.let { runCatching { wm.removeView(it) } }; panel = null; status = null }

    private fun togglePanel(size: Int) {
        if (panel != null) { hidePanel(); return }
        val a = app
        fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; isAllCaps = false; textSize = 12f; setOnClickListener { f() } }
        val st = TextView(this).apply { setTextColor(Color.WHITE); textSize = 13f; text = "Idle"; setPadding(dp(6), dp(4), dp(6), dp(6)) }; status = st
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply { setColor(0xEE1B1450.toInt()); cornerRadius = dp(22).toFloat(); setStroke(dp(1), 0xFF38B6FF.toInt()) }
            addView(TextView(context).apply { text = "MAYA"; setTextColor(0xFF38B6FF.toInt()); textSize = 15f; typeface = Typeface.DEFAULT_BOLD })
            addView(st)
            addView(LinearLayout(context).apply {
                addView(btn("🎤 Speak") {
                    val p = last ?: return@btn
                    if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { st.text = "Microphone permission missing"; return@btn }
                    val lang = p.g("lang", "bn")
                    a.voice.listen(lang) { text -> scope.launch {
                        val reply = a.assistant.respond(a.assistant.voiceChatId(), text, voice = true)
                        a.voice.speak(reply, lang, p.g("speed", "1.0").toFloat(), p.g("pitch", "1.1").toFloat(), p.g("voice_name", ""))
                    } }
                })
                addView(btn("Stop") { a.voice.stopSpeaking(); a.voice.cancelListening() })
            })
            addView(LinearLayout(context).apply {
                addView(btn("Open app") { startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); hidePanel() })
                addView(btn("Hide") { hidePanel() })
                addView(btn("Quit") { stopSelf() })
            })
        }
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START; x = (bx - dp(160)).coerceAtLeast(dp(8)); y = by + size + dp(8) }
        runCatching { wm.addView(col, lp); panel = col }
    }

    private fun applyGlow(p: Preferences, s: VoiceManager.St, l: Float) {
        val show = p.gb("glow_on", false) && (p.g("glow_mode", "always") == "always" || s == VoiceManager.St.SPEAKING)
        if (!show) { glow?.let { runCatching { wm.removeView(it) } }; glow = null; return }
        if (glow == null) {
            val g = GlowView(this)
            val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
            runCatching { wm.addView(g, lp); glow = g }
        }
        glow?.apply { colorIdx = p.gi("glow_color", 0); intensity = p.gf("glow_light", 0.8f); level = if (s == VoiceManager.St.SPEAKING || s == VoiceManager.St.LISTENING) l.coerceAtLeast(0.25f) else 0.15f }
    }

    override fun onDestroy() {
        running = false; scope.cancel()
        listOf<View?>(bubble, panel, glow).forEach { v -> v?.let { runCatching { wm.removeView(it) } } }
        super.onDestroy()
    }
}

/** Light around the screen edge. Colour index 0 = rainbow (moves around the screen). */
class GlowView(ctx: Context) : View(ctx) {
    var colorIdx = 0; var intensity = 0.8f; var level = 0.2f
    private var phase = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 14f * resources.displayMetrics.density; maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL) }
    private val solid = intArrayOf(0, 0xFF00E5FF.toInt(), 0xFF3D6BFF.toInt(), 0xFFB04CFF.toInt(), 0xFFFF4FA3.toInt(), 0xFFFF3030.toInt(), 0xFFFF9500.toInt(), 0xFF22FF6A.toInt(), 0xFFFFFFFF.toInt())
    private val rainbow = intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED)
    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    override fun onDraw(c: Canvas) {
        phase = (phase + 1.6f) % 360f
        val cols = if (colorIdx in 1..8) intArrayOf(solid[colorIdx], solid[colorIdx]) else rainbow
        val sg = SweepGradient(width / 2f, height / 2f, if (cols.size == 2) intArrayOf(cols[0], cols[1], cols[0]) else cols, null)
        sg.setLocalMatrix(Matrix().apply { setRotate(phase, width / 2f, height / 2f) })
        paint.shader = sg; paint.alpha = (255 * intensity * (0.4f + 0.6f * level)).toInt().coerceIn(0, 255)
        val inset = paint.strokeWidth / 2
        c.drawRoundRect(RectF(inset, inset, width - inset, height - inset), 60f, 60f, paint)
        postInvalidateOnAnimation()
    }
}
