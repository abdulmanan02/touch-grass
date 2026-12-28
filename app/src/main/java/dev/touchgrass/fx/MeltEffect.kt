package dev.touchgrass.fx

import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

class MeltEffect(feedback: Feedback) : Effect(feedback) {
    private class Drip(val half: Float, val rate: Float, val phase: Float, val dropSpeed: Float)

    private val rnd = Random(System.nanoTime())
    private val drips = List(COUNT) {
        Drip(rnd.range(0.24f, 0.38f), rnd.range(0.35f, 1f), rnd.nextFloat(), rnd.range(0.16f, 0.3f))
    }
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xB01C6B2A.toInt() }
    private val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = 0x90F4FFE0.toInt() }
    private var untilSound = 0f

    override fun resize(width: Float, height: Float) {
        super.resize(width, height)
        fill.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFFA6F04B.toInt(), 0xFF4FC23C.toInt(), 0xFF1F8F3F.toInt()), null, Shader.TileMode.CLAMP)
        rim.strokeWidth = 2.5f * u
    }

    override fun draw(c: Canvas, level: Float, scene: Scene, t: Float, dt: Float) {
        val slot = w / COUNT
        val base = h * 0.13f * level
        path.reset()
        path.moveTo(-10f * u, -10f * u)
        path.lineTo(-10f * u, base)
        path.lineTo(0f, base)
        for ((i, d) in drips.withIndex()) {
            val cx = (i + 0.5f) * slot + sin(t * 0.5f + d.phase * 6) * slot * 0.04f
            val r = d.half * slot
            val tip = tip(d, level, base, t)
            val neck = min(slot * 0.7f, (tip - base) * 0.5f)
            val x0 = i * slot; val x1 = x0 + slot
            path.cubicTo(lerp(x0, cx - r, 0.7f), base, cx - r * 0.8f, base + neck * 0.3f, cx - r * 0.8f, base + neck)
            path.cubicTo(cx - r * 0.8f, tip - r * 1.6f, cx - r * 1.15f, tip - r, cx - r * 1.05f, tip - r * 0.3f)
            path.cubicTo(cx - r * 0.9f, tip + r * 0.75f, cx + r * 0.9f, tip + r * 0.75f, cx + r * 1.05f, tip - r * 0.3f)
            path.cubicTo(cx + r * 1.15f, tip - r, cx + r * 0.8f, tip - r * 1.6f, cx + r * 0.8f, base + neck)
            path.cubicTo(cx + r * 0.8f, base + neck * 0.3f, lerp(x1, cx + r, 0.7f), base, x1, base)
        }
        path.lineTo(w + 10f * u, base)
        path.lineTo(w + 10f * u, -10f * u)
        path.close()
        c.drawPath(path, fill)
        c.drawPath(path, rim)

        for ((i, d) in drips.withIndex()) {
            val cx = (i + 0.5f) * slot + sin(t * 0.5f + d.phase * 6) * slot * 0.04f
            val r = d.half * slot
            val tip = tip(d, level, base, t)
            gloss.strokeWidth = r * 0.22f
            if (tip - base > r * 3) c.drawLine(cx - r * 0.4f, base + r * 1.2f, cx - r * 0.4f, tip - r * 1.5f, gloss)
            c.drawPoint(cx - r * 0.45f, tip - r * 0.5f, gloss)
            if (level > 0.2f) {
                val p = (t * d.dropSpeed + d.phase) % 1f
                val y = tip + (h + r * 2 - tip) * p * p
                val size = r * 0.55f * smooth(p * 5)
                c.drawOval(cx - size * 0.8f, y - size * 1.3f, cx + size * 0.8f, y + size, fill)
            }
        }
        untilSound -= dt
        if (untilSound <= 0) { feedback.play(Sound.SQUELCH); untilSound = rnd.range(7f, 14f) }
    }

    private fun tip(d: Drip, level: Float, base: Float, t: Float) =
        base + 14 * u * level + h * 0.8f * level.pow(1.25f) * d.rate + sin(t * 1.3f + d.phase * 6) * 5 * u * level

    override fun hidden() { untilSound = 0f }
    private companion object { const val COUNT = 9 }
}
