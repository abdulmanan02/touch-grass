package dev.touchgrass.fx

import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

class CobwebEffect(feedback: Feedback) : Effect(feedback) {
    private class Web(val angles: FloatArray, val lengths: FloatArray, val size: Float)

    private val rnd = Random(System.nanoTime())
    private val webs = List(4) {
        Web(FloatArray(SPOKES) { i -> ((i + if (i in 1 until SPOKES - 1) rnd.range(-0.2f, 0.2f) else 0f) / (SPOKES - 1)) * (PI / 2).toFloat() },
            FloatArray(SPOKES) { rnd.range(0.8f, 1f) }, rnd.range(0.75f, 1.05f))
    }
    private val path = Path()
    private var builtFor = -1f
    private val thread = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xF2FFFFFF.toInt(); strokeCap = Paint.Cap.ROUND }
    private val shade = Paint(thread).apply { color = 0x80303840.toInt() }
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B1520.toInt() }
    private val leg = Paint(thread).apply { color = body.color }
    private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    override fun resize(width: Float, height: Float) {
        super.resize(width, height); builtFor = -1f
        thread.strokeWidth = 1.3f * u; shade.strokeWidth = 3.4f * u; leg.strokeWidth = 1.8f * u
    }

    override fun draw(c: Canvas, level: Float, scene: Scene, t: Float, dt: Float) {
        if (abs(level - builtFor) > 0.003f) { build(level); builtFor = level }
        c.drawPath(path, shade)
        c.drawPath(path, thread)
        if (level > 0.3f) spider(c, level, t)
    }

    private fun build(level: Float) {
        path.reset()
        for ((n, web) in webs.withIndex()) {
            val ox = if (n % 2 == 0) 0f else w; val oy = if (n < 2) 0f else h
            val sx = if (n % 2 == 0) 1 else -1; val sy = if (n < 2) 1 else -1
            val reach = minOf(w, h) * (0.12f + 0.83f * level) * web.size
            fun x(i: Int, r: Float) = ox + sx * cos(web.angles[i]) * r * web.lengths[i]
            fun y(i: Int, r: Float) = oy + sy * sin(web.angles[i]) * r * web.lengths[i]
            for (i in 0 until SPOKES) { path.moveTo(ox, oy); path.lineTo(x(i, reach), y(i, reach)) }
            val rings = 3 + (level * 7).toInt()
            for (k in 1..rings) {
                val r = reach * 0.95f * k / rings
                path.moveTo(x(0, r), y(0, r))
                for (i in 1 until SPOKES) {
                    val mx = (x(i - 1, r) + x(i, r)) / 2; val my = (y(i - 1, r) + y(i, r)) / 2
                    path.quadTo(lerp(ox, mx, 0.8f), lerp(oy, my, 0.8f), x(i, r), y(i, r))
                }
            }
        }
    }

    private fun spider(c: Canvas, level: Float, t: Float) {
        val x = w * 0.78f + sin(t * 0.9f) * 9 * u
        val y = h * (0.08f + 0.3f * level) + sin(t * 0.6f) * 22 * u
        val r = 11 * u
        c.drawLine(w * 0.78f, 0f, x, y, shade); c.drawLine(w * 0.78f, 0f, x, y, thread)
        for (side in intArrayOf(-1, 1)) for (i in 0..3) {
            val wiggle = sin(t * 5 + i) * 2 * u
            val ky = y + (i - 2.2f) * r * 0.8f + wiggle
            c.drawLine(x, y, x + side * r * 1.7f, ky, leg)
            c.drawLine(x + side * r * 1.7f, ky, x + side * r * 2.2f, ky + r * 1.1f, leg)
        }
        c.drawCircle(x, y, r, body)
        c.drawCircle(x, y + r * 1.1f, r * 0.7f, body)
        for (side in intArrayOf(-1, 1)) {
            c.drawCircle(x + side * r * 0.28f, y + r * 1.25f, r * 0.24f, eye)
            c.drawCircle(x + side * r * 0.28f, y + r * 1.3f, r * 0.11f, body)
        }
    }

    private companion object { const val SPOKES = 6 }
}
