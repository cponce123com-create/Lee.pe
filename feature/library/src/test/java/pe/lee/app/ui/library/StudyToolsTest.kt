package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyToolsTest {
    @Test
    fun paragraphsRejoinSplitUnicodeLines() {
        assertEquals(listOf("árbol", "flor"), paragraphs(listOf("ár", "bol\r\n\n flor ")))
    }

    @Test
    fun intervalsGrowAndReset() {
        assertEquals(1 to 1, nextReview(0, true))
        assertEquals(2 to 3, nextReview(1, true))
        assertEquals(6 to 60, nextReview(Int.MAX_VALUE, true))
        assertEquals(0 to 1, nextReview(4, false))
    }

    @Test
    fun mapUsesDistinctUnicodeTags() {
        assertEquals(listOf("#acción", "#libro_2"), topics("#Acción #acción #libro_2 a#b"))
    }
}
