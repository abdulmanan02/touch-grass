package dev.touchgrass.fx

import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

class CrackEffect(feedback: Feedback) : Effect(feedback) {
    /** Shape is in unit coordinates (radius 1), position in screen fractions, so rotation is fine. */
    private class Impact(val x: Float, val y: Float, val size: Float, val lines: Path, val shards: Path) {
        var age = 0f
    }

    private val rnd = Random(System.nanoTime())
    private val impacts = ArrayList<Impact>()
    private val matrix = Matrix()
    private val scaled = Path()
    private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeJoin = Paint.Join.BEVEL }
    private val dark = Paint(light).apply { color = 0xC0101418.toInt() }
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x50FFFFFF }
    private var sinceSpawn = 99f
    private var level = 0f

    /** Another app's touches arrive without a position (Android hides it), so fall back to random. */
    fun touch(px: Float, py: Float) {
        if (level <= 0.001f || sinceSpawn < 0.8f || impacts.size >= MAX) return
        val hidden = px == 0f && py == 0f
        android.util.Log.i("TouchGrass", if (hidden) "crack from tap, position hidden" else "crack from tap")
        if (hidden) spawn() else spawn(px / w, py / h)
    }

    override fun draw(c: Canvas, level: Float, scene: Scene, t: Float, dt: Float) {
        this.level = level
        sinceSpawn += dt
        val wanted = 1 + (level * 6).toInt()
        if (impacts.size < wanted && sinceSpawn > 0.9f) spawn()
        light.strokeWidth = 1.3f * u
        dark.strokeWidth = 3f * u
        for (i in impacts) {
            i.age += dt
            val grow = 1 - (1 - (i.age / 0.35f).coerceAtMost(1f)).pow(3)
            val r = minOf(w, h) * (0.3f + 0.65f * level) * i.size * grow
            matrix.setScale(r, r)
            matrix.postTranslate(i.x * w, i.y * h)
            i.shards.transform(matrix, scaled); c.drawPath(scaled, glass)
            i.lines.transform(matrix, scaled)
            c.save(); c.translate(1.2f * u, 1.4f * u); c.drawPath(scaled, dark); c.restore()
            c.drawPath(scaled, light)
        }
    }

    /** The glass "heals" only when the damage does, so cracks survive a quick exit. */
    fun heal() { impacts.clear(); sinceSpawn = 99f; level = 0f }

    private fun spawn(x: Float = rnd.range(0.12f, 0.88f), y: Float = rnd.range(0.12f, 0.88f)) {
        sinceSpawn = 0f
        impacts += build(x, y)
        feedback.play(Sound.CRACK)
        feedback.buzz(45)
    }

    private fun build(x: Float, y: Float): Impact {
        val lines = Path(); val shards = Path()
        val n = rnd.nextInt(10, 15)
        val steps = 8
        val rays = List(n) { i ->
            var angle = (i + rnd.range(-0.3f, 0.3f)) / n * 2 * PI.toFloat()
            val length = rnd.range(0.45f, 1f)
            var px = 0f; var py = 0f
            val points = ArrayList<PointF>()
            points += PointF(0f, 0f)
            repeat(steps) {
                angle += rnd.range(-0.16f, 0.16f)
                px += cos(angle) * length / steps; py += sin(angle) * length / steps
                points += PointF(px, py)
            }
            points
        }
        for (ray in rays) {
            lines.moveTo(0f, 0f)
            ray.drop(1).forEach { lines.lineTo(it.x, it.y) }
            if (rnd.nextFloat() < 0.7f) {
                val from = ray[rnd.nextInt(3, steps)]
                val a = atan2(from.y, from.x) + (if (rnd.nextBoolean()) 1 else -1) * rnd.range(0.4f, 0.9f)
                val len = rnd.range(0.1f, 0.3f)
                lines.moveTo(from.x, from.y)
                lines.lineTo(from.x + cos(a) * len * 0.5f, from.y + sin(a) * len * 0.5f)
                lines.lineTo(from.x + cos(a + 0.2f) * len, from.y + sin(a + 0.2f) * len)
            }
        }
        for (i in rays.indices) {
            val a = rays[i]; val b = rays[(i + 1) % n]
            for (ring in intArrayOf(1, 2, 4, 6)) if (rnd.nextFloat() < 0.85f - ring * 0.09f) {
                val p = a[ring]; val q = b[ring]
                lines.moveTo(p.x, p.y)
                lines.lineTo((p.x + q.x) * 0.47f, (p.y + q.y) * 0.47f)
                lines.lineTo(q.x, q.y)
                if (ring <= 2 && rnd.nextFloat() < 0.5f) {
                    shards.moveTo(0f, 0f); shards.lineTo(p.x, p.y); shards.lineTo(q.x, q.y); shards.close()
                }
            }
        }
        return Impact(x, y, rnd.range(0.7f, 1.1f), lines, shards)
    }

    private companion object { const val MAX = 14 }
}
