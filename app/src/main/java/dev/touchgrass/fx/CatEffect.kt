package dev.touchgrass.fx

import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

/** Walks in from the side, then sits facing you. Drawn in a 200-unit box around its feet. */
class CatEffect(feedback: Feedback) : Effect(feedback) {
    private var age = 0f
    private var untilMeow = 0f
    private var fromLeft = true
    private val fur = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF0933B.toInt() }
    private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC9661B.toInt() }
    private val cream = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFEBD0.toInt() }
    private val pink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF08C96.toInt() }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A1A12.toInt() }
    private val iris = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB6DB4C.toInt() }
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x50000000 }
    private val limb = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()

    override fun hidden() { age = 0f; untilMeow = 0f }

    override fun draw(c: Canvas, level: Float, scene: Scene, t: Float, dt: Float) {
        if (age == 0f) fromLeft = Random.nextBoolean()
        age += dt
        val size = minOf(w, h) * (0.55f + 0.4f * level) / 200f
        val p = age / WALK_SECONDS
        val feet = h * 0.5f + 95 * size
        val x = if (p >= 1) w / 2 else lerp(-110 * size, w / 2, p).let { if (fromLeft) it else w - it }
        c.save()
        c.translate(x, feet)
        c.scale(size, size)
        if (p < 1) {
            if (!fromLeft) c.scale(-1f, 1f)
            walking(c, age)
        } else {
            untilMeow -= dt
            if (untilMeow <= 0) { feedback.play(Sound.MEOW); feedback.buzz(25); untilMeow = Random.range(9f, 18f) }
            sitting(c, t)
        }
        c.restore()
    }

    private fun stroke(color: Paint, width: Float) = limb.apply { this.color = color.color; strokeWidth = width }

    private fun walking(c: Canvas, a: Float) {
        c.drawOval(-75f, -8f, 80f, 8f, shadow)
        val step = a * 7
        c.save(); c.translate(0f, sin(step * 2) * 2)
        for ((i, x) in floatArrayOf(-44f, 40f).withIndex()) leg(c, x + 9, step + PI.toFloat() + i * 1.2f, dark)
        path.reset(); path.moveTo(-58f, -72f)
        path.cubicTo(-95f, -85f, -78f, -125f + sin(a * 4) * 8, -100f, -138f + sin(a * 4) * 8)
        c.drawPath(path, stroke(fur, 13f))
        c.drawRoundRect(-66f, -88f, 62f, -36f, 27f, 27f, fur)
        for (x in floatArrayOf(-38f, -16f, 6f)) c.drawLine(x, -86f, x + 3, -66f, stroke(dark, 7f))
        for ((i, x) in floatArrayOf(-48f, 44f).withIndex()) leg(c, x, step + i * 1.2f, fur)
        c.save(); c.translate(68f, -98f); c.scale(0.68f, 0.68f); head(c, a, true); c.restore()
        c.restore()
    }

    private fun leg(c: Canvas, x: Float, phase: Float, paint: Paint) {
        val swing = sin(phase) * 13; val lift = max(0f, cos(phase)) * 7
        path.reset(); path.moveTo(x, -48f)
        path.quadTo(x + swing * 0.2f + 4, -26f, x + swing, -7f - lift)
        c.drawPath(path, stroke(paint, 14f))
        c.drawOval(x + swing - 8, -13f - lift, x + swing + 13, -lift, if (paint === fur) cream else paint)
    }

    private fun sitting(c: Canvas, t: Float) {
        c.drawOval(-72f, -10f, 78f, 10f, shadow)
        val flick = sin(t * 1.7f) * 14
        path.reset(); path.moveTo(38f, -14f)
        path.cubicTo(95f, 4f, 100f, -36f, 84f + flick, -66f)
        c.drawPath(path, stroke(fur, 15f))
        c.drawCircle(84f + flick, -66f, 8f, dark)
        val breathe = sin(t * 2) * 1.5f
        path.reset(); path.moveTo(-32f, -108f)
        path.cubicTo(-52f - breathe, -80f, -66f - breathe, -30f, -50f, -4f)
        path.quadTo(0f, 6f, 50f, -4f)
        path.cubicTo(66f + breathe, -30f, 52f + breathe, -80f, 32f, -108f)
        path.close()
        c.drawPath(path, fur)
        c.drawOval(-26f, -92f, 26f, -22f, cream)
        for (s in intArrayOf(-1, 1)) {
            c.drawLine(s * 45f, -58f, s * 33f, -54f, stroke(dark, 6f))
            c.drawLine(s * 51f, -40f, s * 38f, -37f, stroke(dark, 6f))
            c.drawOval(s * 48f - 16, -26f, s * 48f + 16, 4f, fur)
            c.drawLine(s * 15f, -50f, s * 16f, -8f, stroke(fur, 19f))
            c.drawOval(s * 17f - 14, -15f, s * 17f + 14, 5f, cream)
            for (k in -1..1 step 2) c.drawLine(s * 17f + k * 4.5f, -4f, s * 17f + k * 4.5f, 2f, stroke(dark, 1.5f))
        }
        c.save(); c.translate(0f, -130f); c.rotate(sin(t * 0.7f) * 4); head(c, t, false); c.restore()
    }

    private fun head(c: Canvas, t: Float, walking: Boolean) {
        for (s in intArrayOf(-1, 1)) {
            ear(c, s, 0f, fur); ear(c, s, 7f, pink)
        }
        c.drawOval(-47f, -38f, 47f, 36f, fur)
        for (x in intArrayOf(-11, 0, 11)) c.drawLine(x.toFloat(), -35f, x * 0.8f, -21f, stroke(dark, 5f))
        for (s in intArrayOf(-1, 1)) {
            c.drawLine(s * 45f, 4f, s * 34f, 5f, stroke(dark, 4f))
            c.drawOval(s * 10f - 13, 8f, s * 10f + 13, 29f, cream)
            val blink = if (t % 4.3f < 0.16f) 0.1f else if (walking) 1f else 0.72f
            val ex = s * 20f; val ey = -4f
            c.drawOval(ex - 11, ey - 12 * blink, ex + 11, ey + 12 * blink, iris)
            val look = if (walking) 3f else sin(t * 0.5f) * 3
            c.drawOval(ex - 4 + look, ey - 10 * blink, ex + 4 + look, ey + 10 * blink, ink)
            if (blink > 0.5f) c.drawCircle(ex + look + 3, ey - 4, 2.6f, shine)
            // Flat upper lids: the look of someone who isn't going to move.
            if (!walking) c.drawLine(ex - 12, ey - 9, ex + 12, ey - 9, stroke(dark, 3f))
            for (k in -1..1) c.drawLine(s * 24f, 17f + k * 3, s * 62f, 15f + k * 9f, stroke(cream, 1.6f))
            path.reset(); path.moveTo(0f, 17f); path.quadTo(s * 4f, 24f, s * 10f, 20f)
            c.drawPath(path, stroke(ink, 2f))
        }
        path.reset(); path.moveTo(-5f, 9f); path.lineTo(5f, 9f); path.lineTo(0f, 16f); path.close()
        c.drawPath(path, pink)
    }

    private fun ear(c: Canvas, s: Int, inset: Float, p: Paint) {
        path.reset()
        path.moveTo(s * (43f - inset), -14f - inset)
        path.lineTo(s * (39f - inset * 0.4f), -62f + inset * 1.6f)
        path.lineTo(s * (8f + inset), -34f + inset * 0.2f)
        path.close()
        c.drawPath(path, p)
    }

    private companion object { const val WALK_SECONDS = 4.5f }
}
