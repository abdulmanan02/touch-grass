package dev.touchgrass

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import dev.touchgrass.fx.*
import dev.touchgrass.logic.EffectType
import dev.touchgrass.logic.Settings as Config

/**
 * The single overlay window. It never takes touches or focus, and the whole window stays below the
 * opacity above which Android 12+ refuses to pass touches to the app underneath. Main thread only.
 */
@SuppressLint("StaticFieldLeak") // Holds the application context only.
object Overlay {
    private val main = Handler(Looper.getMainLooper())
    private var view: EffectsView? = null
    private var attached = false
    private var live: Scene? = null
    private var preview: Preview? = null

    private class Preview(val types: List<EffectType>, val config: Config, val startedAt: Long)

    val isShowing get() = attached

    /** Called by the watcher; null takes everything off the screen straight away. */
    fun setLive(context: Context, scene: Scene?) {
        live = scene
        if (scene != null) endPreview()
        refresh(context.applicationContext)
    }

    fun startPreview(context: Context, types: List<EffectType>, config: Config) {
        val app = context.applicationContext
        if (types.isEmpty() || live != null) return
        view?.heal()
        endPreview()
        preview = Preview(types, config, SystemClock.uptimeMillis())
        stepPreview(app)
    }

    fun stopPreview(context: Context) { endPreview(); refresh(context.applicationContext) }

    fun clearAll(context: Context) { live = null; stopPreview(context) }

    /** Damage has been slept off, so next time starts with clean glass. */
    fun heal() { view?.heal() }

    /** Ringing, in a phone call or in a video call. */
    fun inCall(context: Context) = context.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL

    private fun endPreview() { preview = null; main.removeCallbacksAndMessages(null) }

    private fun stepPreview(app: Context) {
        val p = preview ?: return
        val elapsed = SystemClock.uptimeMillis() - p.startedAt
        if (elapsed > PREVIEW_MS || inCall(app)) { stopPreview(app); view?.heal(); return }
        refresh(app)
        main.postDelayed({ stepPreview(app) }, 100)
    }

    private fun previewScene(app: Context, p: Preview): Scene {
        val ramp = ((SystemClock.uptimeMillis() - p.startedAt) / (PREVIEW_MS * 0.7f)).coerceIn(0.06f, 1f)
        return Scene(p.types.associateWith { ramp * p.config.effect(it).intensity }, ramp, "Instagram", 47,
            p.config.customRoasts, p.config.onlyCustomRoasts, p.config.sound, p.config.vibration)
    }

    private fun refresh(app: Context) {
        val scene = live ?: preview?.let { previewScene(app, it) }
        if (scene == null || scene.levels.values.none { it > 0f } || !Settings.canDrawOverlays(app)) detach(app)
        else {
            val v = view ?: EffectsView(app).also { view = it }
            v.scene = scene
            if (!attached) attach(app, v)
        }
    }

    private fun attach(app: Context, v: EffectsView) {
        val params = LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "TouchGrassEffects"
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            val systemMax = app.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch
            alpha = minOf(MAX_OPACITY, systemMax - 0.01f).coerceAtLeast(0f)
        }
        try {
            app.getSystemService(WindowManager::class.java).addView(v, params)
            attached = true
            Log.i("TouchGrass", "overlay on, opacity ${params.alpha}")
        } catch (e: RuntimeException) { // permission withdrawn at just the wrong moment
            Log.w("TouchGrass", "overlay refused", e)
        }
    }

    private fun detach(app: Context) {
        if (!attached) return
        attached = false
        view?.let {
            it.stop()
            try { app.getSystemService(WindowManager::class.java).removeViewImmediate(it) }
            catch (e: IllegalArgumentException) { Log.w("TouchGrass", "overlay already gone", e) }
        }
        Log.i("TouchGrass", "overlay off")
    }

    private const val MAX_OPACITY = 0.79f
    private const val PREVIEW_MS = 10_000L
}

@SuppressLint("ViewConstructor")
private class EffectsView(context: Context) : View(context) {
    var scene: Scene? = null
        set(value) {
            field = value
            sfx.soundOn = value?.sound == true
            sfx.vibrationOn = value?.vibration == true
        }

    private val sfx = Sfx(context)
    private val cracks = CrackEffect(sfx)
    /** Bottom to top. */
    private val effects = listOf(
        EffectType.FOG to FogEffect(sfx), EffectType.COBWEB to CobwebEffect(sfx), EffectType.MELT to MeltEffect(sfx),
        EffectType.CAT to CatEffect(sfx), EffectType.CRACK to cracks, EffectType.ROAST to RoastEffect(sfx),
    )
    private val shown = HashMap<EffectType, Float>()
    private var lastFrame = 0L
    private val start = SystemClock.uptimeMillis()

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w > 0 && h > 0) effects.forEach { it.second.resize(w.toFloat(), h.toFloat()) }
    }

    override fun onDraw(canvas: Canvas) {
        val s = scene ?: return
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1000f).coerceAtMost(0.1f)
        lastFrame = now
        for ((type, effect) in effects) {
            val target = s.levels[type] ?: 0f
            val current = shown[type] ?: 0f
            val level = current + (target - current) * (dt * 2.5f).coerceAtMost(1f)
            shown[type] = level
            if (target > 0f && level > 0.001f) effect.draw(canvas, level, s, (now - start) / 1000f, dt)
            else if (target <= 0f && current > 0f) { effect.hidden(); shown[type] = 0f }
        }
        postInvalidateDelayed(FRAME_MS)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) cracks.touch(event.rawX, event.rawY)
        return false
    }

    fun stop() {
        effects.forEach { it.second.hidden() }
        lastFrame = 0
        sfx.stop()
    }

    fun heal() { cracks.heal(); shown.clear() }

    private companion object { const val FRAME_MS = 24L }
}
