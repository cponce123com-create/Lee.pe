package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingAccessibilityTest {
    @Test
    fun slowTurnPreservesSavedPreferences() {
        assertEquals(PageTurnStyle.SLOW_CURL, savedTurnStyle(null))
        assertEquals(PageTurnStyle.SLOW_CURL, savedTurnStyle("unknown"))
        PageTurnStyle.entries.forEach { assertEquals(it, savedTurnStyle(it.name)) }
        assertTrue(PageTurnStyle.SLOW_CURL.curls)
        assertTrue(PageTurnStyle.CURL.curls)
        assertFalse(PageTurnStyle.SLIDE.curls)
        assertFalse(PageTurnStyle.NONE.curls)
    }

    @Test
    fun completingOnlyAnimatesTheRemainingFold() {
        assertEquals(1100, pageTurnDuration(PageTurnStyle.SLOW_CURL, 0f, 440))
        assertEquals(550, pageTurnDuration(PageTurnStyle.SLOW_CURL, .5f, 440))
        assertEquals(180, pageTurnDuration(PageTurnStyle.SLOW_CURL, 1f, 440))
        assertEquals(440, pageTurnDuration(PageTurnStyle.CURL, .5f, 440))
        assertEquals(480, pageTurnDuration(PageTurnStyle.SLIDE, 0f, 480))
    }

    @Test
    fun bothEdgesSupportSlowStartsButLongPressInTextStillSelects() {
        assertTrue(canStartPageDrag(10f, 400, 2000, 500))
        assertTrue(canStartPageDrag(390f, 400, 2000, 500))
        assertFalse(canStartPageDrag(200f, 400, 500, 500))
        assertTrue(canStartPageDrag(200f, 400, 100, 500))
        assertFalse(canStartPageDrag(0f, 0, 2000, 500))
    }

    @Test
    fun sizeStepsRespectBothBoundsWithoutFloatingPointDrift() {
        var size = 1f
        repeat(5) { size = adjustedTextSize(size, true) }
        assertEquals(LARGE_READER_SIZE, size, 0f)
        repeat(15) { size = adjustedTextSize(size, true) }
        assertEquals(2.5f, size, 0f)
        repeat(20) { size = adjustedTextSize(size, false) }
        assertEquals(.75f, size, 0f)
    }
}
