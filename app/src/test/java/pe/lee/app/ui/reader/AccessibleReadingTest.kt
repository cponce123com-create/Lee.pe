package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class AccessibleReadingTest {
    @Test
    fun pdfShortcutRespectsExistingMagnificationAndLimit() {
        assertEquals(1.75f, accessiblePdfZoom(1f), 0f)
        assertEquals(2.5f, accessiblePdfZoom(2.5f), 0f)
        assertEquals(3f, accessiblePdfZoom(4f), 0f)
    }
}
