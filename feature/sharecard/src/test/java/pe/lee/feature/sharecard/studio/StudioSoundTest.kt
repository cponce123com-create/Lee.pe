@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioSoundTest {
    private val plan = Sequence(Design("Mar", "Ana", "Luna"), duration = 2)

    @Test
    fun mutedBackgroundPreservesVoiceSamples() {
        val speech = shortArrayOf(0, Short.MIN_VALUE, Short.MAX_VALUE, 42)
        val mixer = Mixer(plan.copy(sound = Sound(3, true, 0f)), speech)
        speech.forEachIndexed { index, value -> assertEquals(value, mixer.sample(index)) }
    }

    @Test
    fun backgroundsFadeAtBothEndsAndAreRepeatable() {
        assertEquals(0, Mixer(plan, null).sample(200).toInt())
        for (bed in 1..5) {
            val sequence = plan.copy(sound = Sound(bed))
            val first = Mixer(sequence, null)
            val second = Mixer(sequence, null)
            assertEquals(0, first.sample(0).toInt())
            assertEquals(0, second.sample(0).toInt())
            val samples = (1000..1200).map { first.sample(it) }
            assertTrue(samples.any { it.toInt() != 0 })
            assertEquals(samples, (1000..1200).map { second.sample(it) })
            assertEquals(0, first.sample(2 * SAMPLE_RATE).toInt())
        }
    }

    @Test
    fun suggestionsRespectWholeWordsAndAccents() {
        assertEquals(listOf(6, 46, 20), related("PERÚ, Andes"))
        assertTrue(related("mariposa").isEmpty())
        assertEquals(listOf(2, 19, 37), related("Mar, cielo"))
    }
}
