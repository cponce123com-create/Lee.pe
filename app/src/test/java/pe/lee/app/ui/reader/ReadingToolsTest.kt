@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign

class ReadingToolsTest {
    @Test
    fun dyslexiaSpacingCanBeReducedOrIncreased() {
        val profile = dyslexiaProfile(EpubPreferences())
        assertEquals(FontFamily.OPEN_DYSLEXIC, profile.fontFamily)
        assertEquals(TextAlign.START, profile.textAlign)
        assertEquals(3, spacingLevel(profile))
        assertEquals(0, spacingLevel(spacedProfile(profile, -20)))
        assertEquals(6, spacingLevel(spacedProfile(profile, 90)))
        assertEquals(0.0, spacedProfile(profile, 0).wordSpacing)
    }

    @Test
    fun volumeKeysRemainAvailableForAudioAndMenus() {
        assertFalse(volumeAllowed(true, true, audibleRoom(1, 3)))
        assertTrue(volumeAllowed(true, true, audibleRoom(1, 0)))
        assertTrue(volumeAllowed(true, true, audibleRoom(0, 3)))
        assertTrue(volumeAllowed(true, true, false))
        assertFalse(volumeAllowed(true, true, true))
        assertFalse(volumeAllowed(false, true, false))
        assertFalse(volumeAllowed(true, false, false))
    }

    @Test
    fun scrollingSpeedIsBoundedByViewportAndPace() {
        assertEquals(1.6f, readingStep(1000, 20), .001f)
        assertEquals(readingStep(1000, 5), readingStep(1000, 0), .001f)
        assertEquals(0f, readingStep(-1, 10), .001f)
        assertTrue(readingStep(1000, 120) < readingStep(1000, 10))
    }
}
