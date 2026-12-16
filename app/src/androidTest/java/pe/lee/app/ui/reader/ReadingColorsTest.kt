@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test
import org.readium.r2.navigator.epub.EpubPreferences

// Readium initializes Theme with android.graphics.Color.parseColor.
class ReadingColorsTest {
    @Test
    fun largePrintKeepsLargerSizesAndExistingNavigation() {
        val original = EpubPreferences(fontSize = 2.0, scroll = true)
        val result = seniorProfile(original)
        assertEquals(2.0, result.fontSize)
        assertEquals(true, result.scroll)
        assertEquals(false, result.publisherStyles)
        assertEquals(1.75, seniorProfile(EpubPreferences()).fontSize)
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
}
