package dev.touchgrass.fx

import android.graphics.Canvas
import kotlin.random.Random

/** What the effects need to know about the current moment. */
data class Scene(
    val levels: Map<dev.touchgrass.logic.EffectType, Float>,
    val severity: Float,
    val appName: String,
    val minutes: Int,
    val customRoasts: List<String> = emptyList(),
    val onlyCustomRoasts: Boolean = false,
    val sound: Boolean = true,
    val vibration: Boolean = true,
)

interface Feedback {
    fun play(sound: Sound)
    fun buzz(ms: Long)
}

/** One full-screen effect. Level runs 0..1; all art is drawn from code. */
abstract class Effect(protected val feedback: Feedback) {
    protected var w = 1f
    protected var h = 1f
    /** One four-hundredth of the short side: keeps proportions equal on every screen. */
    protected var u = 1f

    open fun resize(width: Float, height: Float) {
        w = width; h = height; u = minOf(width, height) / 400f
    }

    abstract fun draw(c: Canvas, level: Float, scene: Scene, t: Float, dt: Float)
    /** Called when the effect stops being shown. */
    open fun hidden() {}
}

internal fun Random.range(a: Float, b: Float) = a + nextFloat() * (b - a)
internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
internal fun alpha(argb: Int, a: Float) = (argb and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
