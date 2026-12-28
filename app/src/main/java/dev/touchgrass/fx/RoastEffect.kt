package dev.touchgrass.fx

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import dev.touchgrass.logic.Escalation
import dev.touchgrass.logic.Roasts
import kotlin.random.Random

class RoastEffect(feedback: Feedback) : Effect(feedback) {
    private var line: String? = null
    private var layout: StaticLayout? = null
    private var age = 0f
    private var wait = 0f
    private var y = 0.3f
    private var tilt = 0f
    private var tier = 0
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif-black", Typeface.NORMAL) }
    private val card = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = INK }

    override fun hidden() { layout = null; wait = 0f }
    override fun resize(width: Float, height: Float) { super.resize(width, height); hidden() }

    override fun draw(c: Canvas, level: Float, scene: Scene, t: Float, dt: Float) {
        if (layout == null) {
            wait -= dt
            if (wait > 0) return
            next(scene)
        }
        age += dt
        val current = layout ?: return
        if (age > SHOW) { layout = null; wait = lerp(8f, 1.5f, level); return }
        val pop = if (age < 0.3f) { val p = age / 0.3f; p * (1.6f - 0.6f * p) } else 1f
        val out = smooth((SHOW - age) / 0.3f)
        val pad = 18 * u
        val cw = current.width + pad * 2; val ch = current.height + pad * 2
        c.save()
        c.translate(w / 2, h * y)
        val shake = if (tier == 3) Random.range(-1.2f, 1.2f) else 0f
        c.rotate(tilt + shake)
        c.scale(pop * out, pop * out)
        c.translate(-cw / 2, -ch / 2)
        edge.strokeWidth = 4 * u
        c.drawRoundRect(5 * u, 7 * u, cw + 5 * u, ch + 7 * u, 16 * u, 16 * u, Paint().apply { color = 0x70000000 })
        c.drawRoundRect(0f, 0f, cw, ch, 16 * u, 16 * u, card)
        c.drawRoundRect(0f, 0f, cw, ch, 16 * u, 16 * u, edge)
        c.translate(pad, pad)
        current.draw(c)
        c.restore()
    }

    private fun next(scene: Scene) {
        tier = Escalation.roastTier(scene.severity)
        val picked = Roasts.pick(tier, scene.customRoasts, scene.onlyCustomRoasts, line)
        line = picked
        text.textSize = (21 + tier * 4) * u
        text.color = if (tier == 3) Color.WHITE else INK
        card.color = CARDS[tier]
        val s = Roasts.fill(picked, scene.appName, scene.minutes)
        layout = StaticLayout.Builder.obtain(s, 0, s.length, text, (300 * u).toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(8).build()
        age = 0f
        y = Random.range(0.18f, 0.8f)
        tilt = Random.range(-3f, 3f) * (1 + tier)
        feedback.play(if (tier < 2) Sound.POP else Sound.HORN)
        feedback.buzz(30L + tier * 60)
    }

    private companion object {
        const val SHOW = 5.5f
        const val INK = 0xFF1C1A22.toInt()
        val CARDS = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFE066.toInt(), 0xFFFF9F43.toInt(), 0xFFD7263D.toInt())
    }
}
