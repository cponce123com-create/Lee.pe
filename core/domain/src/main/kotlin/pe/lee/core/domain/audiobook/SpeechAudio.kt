package pe.lee.core.domain.audiobook

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh

/** Cleans each generated line. It never stretches or shifts the voice: that leaves an audible echo. */
object SpeechAudio {
    private const val WINDOWS_PER_SECOND = 100
    private const val SILENCE_RATIO = 0.03f
    private const val SILENCE_FLOOR = 0.004f
    private const val LEAD_WINDOWS = 4
    private const val TAIL_WINDOWS = 9
    private const val VOICED_RATIO = 0.05f
    private const val TARGET_LEVEL = 0.14f
    private const val MIN_GAIN = 0.1f
    private const val MAX_GAIN = 8f
    private const val KNEE = 0.55f
    private const val HEADROOM = 0.35f
    private const val PCM_PEAK = 32767f
    private const val MILLIS = 1000L
    private const val SECONDS_PER_CHARACTER = 0.075f
    private const val FASTEST = 0.45f
    private const val SLOWEST = 2.2f
    private const val SLACK_SECONDS = 1.2f

    /** Removes the silence around a line, sets an even volume and softens its edges. */
    fun finish(samples: FloatArray, sampleRate: Int): ShortArray {
        val voice = trim(samples, sampleRate)
        val gain = gain(voice)
        val fadeIn = (sampleRate / WINDOWS_PER_SECOND).coerceAtMost(voice.size / 4)
        val fadeOut = fadeIn * 3
        return ShortArray(voice.size) { index ->
            val left = voice.size - 1 - index
            val edge = when {
                index < fadeIn -> index / fadeIn.toFloat()
                left < fadeOut -> left / fadeOut.toFloat()
                else -> 1f
            }
            (limit(voice[index] * gain * edge) * PCM_PEAK).toInt().toShort()
        }
    }

    fun silence(milliseconds: Int, sampleRate: Int): ShortArray = ShortArray((milliseconds * sampleRate / MILLIS).toInt())

    /** The model sometimes stops early or rambles. Its duration gives it away. */
    fun isPlausible(text: String, samples: Int, sampleRate: Int): Boolean {
        val expected = text.length * SECONDS_PER_CHARACTER
        return samples / sampleRate.toFloat() in expected * FASTEST..expected * SLOWEST + SLACK_SECONDS
    }

    internal fun trim(samples: FloatArray, sampleRate: Int): FloatArray {
        val window = sampleRate / WINDOWS_PER_SECOND
        val levels = (0..samples.size - window step window).map { rms(samples, it, it + window) }
        val threshold = max(SILENCE_FLOOR, (levels.maxOrNull() ?: 0f) * SILENCE_RATIO)
        val first = levels.indexOfFirst { it > threshold }
        if (first < 0) return FloatArray(0)
        val start = (first - LEAD_WINDOWS).coerceAtLeast(0) * window
        val end = ((levels.indexOfLast { it > threshold } + TAIL_WINDOWS) * window).coerceAtMost(samples.size)
        return samples.copyOfRange(start, end)
    }

    private fun gain(voice: FloatArray): Float {
        val floor = (voice.maxOfOrNull { abs(it) } ?: 0f) * VOICED_RATIO
        val voiced = voice.filter { abs(it) > floor }.toFloatArray()
        if (voiced.isEmpty()) return 1f
        return (TARGET_LEVEL / rms(voiced, 0, voiced.size)).coerceIn(MIN_GAIN, MAX_GAIN)
    }

    private fun limit(value: Float): Float {
        val size = abs(value)
        return if (size <= KNEE) value else sign(value) * (KNEE + HEADROOM * tanh((size - KNEE) / HEADROOM))
    }

    private fun rms(samples: FloatArray, from: Int, to: Int): Float {
        var sum = 0.0
        for (index in from until to) sum += samples[index].toDouble() * samples[index]
        return sqrt(sum / (to - from)).toFloat()
    }
}
