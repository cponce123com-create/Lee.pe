package pe.lee.core.domain.audiobook

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechAudioTest {
    private val rate = 24_000

    private fun tone(level: Float, seconds: Float) = FloatArray((rate * seconds).toInt()) {
        (level * sin(2 * PI * 180 * it / rate)).toFloat()
    }

    @Test
    fun removesOuterSilenceAndEvensTheVolume() {
        val quiet = SpeechAudio.finish(FloatArray(rate) + tone(0.03f, 1f) + FloatArray(rate), rate)
        val loud = SpeechAudio.finish(tone(0.9f, 1f), rate)

        assertTrue(quiet.size in rate..rate + rate / 5)
        val peaks = listOf(quiet, loud).map { audio -> audio.maxOf { abs(it.toInt()) } }
        assertEquals(1f, peaks[0] / peaks[1].toFloat(), 0.15f)
        assertEquals(0, quiet.first().toInt())
        assertEquals(0, quiet.last().toInt())
    }

    @Test
    fun handlesSilentAudioAndPauses() {
        assertEquals(0, SpeechAudio.finish(FloatArray(rate), rate).size)
        assertEquals(0, SpeechAudio.finish(FloatArray(0), rate).size)
        assertEquals(rate / 2, SpeechAudio.silence(500, rate).size)
    }

    @Test
    fun neverClips() {
        val spike = tone(0.02f, 1f).also { it[it.size / 2] = 1f }
        assertTrue(SpeechAudio.finish(spike, rate).all { abs(it.toInt()) < Short.MAX_VALUE })
    }

    @Test
    fun rejectsTruncatedOrRamblingLines() {
        val text = "El barco salió temprano y volvió con las redes vacías."
        assertTrue(SpeechAudio.isPlausible(text, rate * 3, rate))
        assertFalse(SpeechAudio.isPlausible(text, rate / 2, rate))
        assertFalse(SpeechAudio.isPlausible(text, rate * 30, rate))
        assertTrue(SpeechAudio.isPlausible("¿Y?", rate / 3, rate))
    }
}
