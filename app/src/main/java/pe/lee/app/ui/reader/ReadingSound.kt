@file:Suppress("MagicNumber")

package pe.lee.app.ui.reader

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

internal const val READING_RATE = 22050

/** Filtered noise and short envelopes, generated locally without audio files or microphone access. */
internal class ReadingSound(seed: Int) {
    private val random = Random(seed)
    private var low = 0.0
    private var mid = 0.0
    private var burst = 0.0
    private var tick = 0L

    fun fill(buffer: ShortArray, ambience: Int, paper: Int, gain: Int) {
        val volume = gain.coerceIn(0, 10) * 2400.0
        for (index in buffer.indices) {
            val noise = random.nextDouble(-1.0, 1.0)
            low += .024 * (noise - low)
            mid += .22 * (noise - mid)
            val time = tick++.toDouble() / READING_RATE
            val sample = if (paper != 0) rustle(noise, paper, time) else room(noise, ambience, time)
            buffer[index] = (sample.coerceIn(-1.0, 1.0) * volume).toInt().toShort()
        }
    }

    private fun rustle(noise: Double, paper: Int, time: Double): Double {
        val phase = (time / paperDuration(paper)).coerceIn(0.0, 1.0)
        val envelope = sin(PI * phase) * (.7 + .3 * sin(phase * 19))
        val surface = when (paper) {
            1 -> (noise - mid) * .42
            2 -> mid + low
            else -> low * 2.4 + mid * .5
        }
        return surface * envelope
    }

    private fun room(noise: Double, ambience: Int, time: Double): Double {
        if (random.nextDouble() < .00018) burst = random.nextDouble()
        burst *= .998
        return when (ambience) {
            1 -> mid * .52 + noise * burst * .17
            2 -> low * 1.4 + burst * .09 * sin(2 * PI * 936 * time)
            3 -> low * 1.8 + noise * burst * burst * .64
            4 -> low * .45 + mid * .25 * sin(PI * (time % 9.0).coerceAtMost(1.0))
            else -> 0.0
        }
    }
}

internal fun paperDuration(paper: Int): Double = when (paper) {
    1 -> .24
    2 -> .38
    else -> .55
}
