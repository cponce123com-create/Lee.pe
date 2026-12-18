@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.readium.r2.navigator.epub.EpubPreferences

class AccessibleReadingTest {
    @Test
    fun seniorKeepsLargerText() {
        assertEquals(1.75, seniorProfile(EpubPreferences()).fontSize)
        assertEquals(2.25, seniorProfile(EpubPreferences(fontSize = 2.25)).fontSize)
    }

    @Test
    fun contrastReversesColorsWithoutChangingSize() {
        val light = contrasted(EpubPreferences(fontSize = 2.0), false)
        val dark = contrasted(light, true)
        assertNotEquals(light.textColor, light.backgroundColor)
        assertEquals(light.textColor, dark.backgroundColor)
        assertEquals(light.backgroundColor, dark.textColor)
        assertEquals(2.0, dark.fontSize)
        assertEquals(false, dark.publisherStyles)
    }

    @Test
    fun pdfShortcutRespectsExistingMagnificationAndLimit() {
        assertEquals(1.75f, accessiblePdfZoom(1f), 0f)
        assertEquals(2.5f, accessiblePdfZoom(2.5f), 0f)
        assertEquals(3f, accessiblePdfZoom(4f), 0f)
    }
}
