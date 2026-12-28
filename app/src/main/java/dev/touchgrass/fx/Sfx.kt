package dev.touchgrass.fx

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import java.util.concurrent.Executors
import kotlin.math.*
import kotlin.random.Random

enum class Sound(val seconds: Float) { CRACK(0.35f), SQUELCH(0.5f), MEOW(0.75f), POP(0.12f), HORN(0.7f) }

/** Every sound is synthesised on the fly. Follows the phone's silent switch and ring volume. */
class Sfx(private val context: Context) : Feedback {
    var soundOn = true
    var vibrationOn = true
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
    private val worker = Executors.newSingleThreadExecutor()
    private val samples = HashMap<Sound, ShortArray>()
    @Volatile private var playing: AudioTrack? = null
    @Volatile private var generation = 0

    override fun buzz(ms: Long) {
        if (vibrationOn && audio.ringerMode != AudioManager.RINGER_MODE_SILENT)
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun play(sound: Sound) {
        if (!soundOn || audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val mine = generation
        worker.execute {
            try {
                val pcm = samples.getOrPut(sound) { synth(sound) }
                if (mine != generation) return@execute
                playing?.release()
                playing = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
                    .also { it.write(pcm, 0, pcm.size); it.play() }
            } catch (e: Exception) {
                Log.w("TouchGrass", "sound failed", e)
            }
        }
    }

    fun stop() {
        generation++
        vibrator.cancel()
        worker.execute { playing?.release(); playing = null }
    }

    private fun synth(s: Sound): ShortArray {
        val rnd = Random(s.ordinal)
        var phase = 0.0
        var low = 0f
        fun tone(freq: Float): Float { phase += freq / RATE; return (phase % 1.0).toFloat() }
        fun sine(freq: Float) = sin(tone(freq) * 2 * PI.toFloat())
        val clicks = List(9) { rnd.nextFloat() * 0.22f }
        val n = (s.seconds * RATE).toInt()
        return ShortArray(n) { i ->
            val t = i.toFloat() / RATE; val p = t / s.seconds
            val noise = rnd.nextFloat() * 2 - 1
            val v = when (s) {
                Sound.CRACK -> noise * (exp(-t * 45) + clicks.sumOf { k -> if (t > k) exp(-(t - k) * 260).toDouble() else 0.0 }.toFloat() * 0.6f)
                Sound.SQUELCH -> { low += (noise - low) * 0.08f; (sine(130 + 170 * sin(p * 9).pow(2)) * 0.6f + low) * sin(p * PI.toFloat()) }
                Sound.MEOW -> {
                    val f = 480 + 330 * sin((p * 0.9f + 0.05f) * PI.toFloat()) + 12 * sin(t * 40)
                    val saw = tone(f) * 2 - 1
                    low += (saw - low) * (0.08f + 0.3f * sin(p * PI.toFloat()))
                    low * sin(p * PI.toFloat()).pow(0.6f)
                }
                Sound.POP -> sine(320 + 900 * p) * exp(-t * 30)
                Sound.HORN -> (if (tone(if (p < 0.35f) 233f else 165f) < 0.5f) 0.5f else -0.5f) * (1 - p).pow(0.5f)
            }
            (v.coerceIn(-1f, 1f) * 14_000).toInt().toShort()
        }
    }

    private companion object { const val RATE = 22_050 }
}
