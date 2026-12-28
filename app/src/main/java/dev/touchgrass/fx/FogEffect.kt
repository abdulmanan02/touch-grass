package dev.touchgrass.fx

import android.graphics.*
import kotlin.random.Random

class FogEffect(feedback: Feedback) : Effect(feedback) {
    private val shader = BitmapShader(noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    private val cloud = Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = this@FogEffect.shader }
    private val haze = Paint()
    private val matrix = Matrix()

    override fun draw(c: Canvas, level: Float, scene: Scene, t: Float, dt: Float) {
        // A bank of haze rises from the bottom while cloud drifts everywhere.
        val top = h * (1f - 1.5f * level)
        haze.shader = LinearGradient(0f, top, 0f, top + h * 0.5f, 0x00E6EDF2, alpha(0xE6EDF2, 0.35f + 0.55f * level), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, haze)
        layer(c, t * 9 * u, t * 2 * u, 2.2f, level)
        layer(c, -t * 14 * u, t * 3 * u, 1.3f, level * 0.8f)
    }

    private fun layer(c: Canvas, dx: Float, dy: Float, scale: Float, a: Float) {
        val s = 400 * u * scale / SIZE
        matrix.setScale(s, s); matrix.postTranslate(dx, dy)
        shader.setLocalMatrix(matrix)
        cloud.alpha = (smooth(a * 1.3f) * 255).toInt()
        c.drawRect(0f, 0f, w, h, cloud)
    }

    private companion object {
        const val SIZE = 128

        /** Tileable fractal value noise as a white bitmap with varying alpha. */
        fun noise(): Bitmap {
            val sum = FloatArray(SIZE * SIZE)
            var amp = 0.5f
            for (cells in intArrayOf(4, 8, 16, 32)) {
                val rnd = Random(cells * 31)
                val grid = FloatArray(cells * cells) { rnd.nextFloat() }
                for (y in 0 until SIZE) for (x in 0 until SIZE) {
                    val fx = x.toFloat() * cells / SIZE; val fy = y.toFloat() * cells / SIZE
                    val x0 = fx.toInt(); val y0 = fy.toInt()
                    val x1 = (x0 + 1) % cells; val y1 = (y0 + 1) % cells
                    val a = lerp(grid[y0 * cells + x0], grid[y0 * cells + x1], smooth(fx - x0))
                    val b = lerp(grid[y1 * cells + x0], grid[y1 * cells + x1], smooth(fx - x0))
                    sum[y * SIZE + x] += amp * lerp(a, b, smooth(fy - y0))
                }
                amp /= 2
            }
            val pixels = IntArray(SIZE * SIZE) { alpha(0xF4F7FA, smooth((sum[it] - 0.25f) / 0.45f)) }
            return Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888)
        }
    }
}
