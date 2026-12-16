@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount

class ReadingExperienceTest {
    @Test
    fun paceLearnsFromThreeAdvancesAndExcludesInterruptions() {
        val pace = ReadingPace()
        assertNull(pace.record(Double.NaN, 0))
        assertNull(pace.record(0.0, 0))
        assertNull(pace.record(1.0 / 32, 60000))
        assertNull(pace.record(2.0 / 32, 120000))
        pace.pause()
        assertNull(pace.record(2.0 / 32, 300000))
        assertEquals(29, pace.record(3.0 / 32, 360000))
        assertEquals(16, pace.record(.5, 380000))
        assertEquals(0, pace.record(1.0, 400000))
    }

    @Test
    fun spreadRespectsScrollAndOrientation() {
        val prefs = EpubPreferences(scroll = false)
        assertEquals(ColumnCount.ONE, spreadProfile(prefs, true, false).columnCount)
        assertEquals(ColumnCount.TWO, spreadProfile(prefs, true, true).columnCount)
        assertEquals(prefs, spreadProfile(prefs, false, true))
        val scroll = prefs.copy(scroll = true)
        assertEquals(scroll, spreadProfile(scroll, true, true))
    }

    @Test
    fun papersRoundTripWithoutAlteringTextSize() {
        val prefs = EpubPreferences(fontSize = 1.75)
        for (index in 0..4) {
            val result = paperProfile(prefs, index)
            assertEquals(index, paperIndex(result))
            assertEquals(prefs.fontSize, result.fontSize)
        }
    }

    @Test
    fun soundsAreDistinctAndRespectMute() {
        fun samples(room: Int, sheet: Int, level: Int) = ShortArray(2048).also { ReadingSound(1).fill(it, room, sheet, level) }
        assertTrue(samples(1, 0, 0).all { it.toInt() == 0 })
        assertTrue(samples(0, 0, 9).all { it.toInt() == 0 })
        assertEquals(4, (1..4).map { samples(it, 0, 5).contentHashCode() }.distinct().size)
        assertEquals(3, (1..3).map { samples(0, it, 5).contentHashCode() }.distinct().size)
    }
}
