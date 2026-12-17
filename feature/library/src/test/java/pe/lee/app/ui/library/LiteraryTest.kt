package pe.lee.app.ui.library

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiteraryTest {
    @Test
    fun anniversariesRequireAValidPreviousYear() {
        val today = LocalDate.of(2024, 2, 29)
        assertTrue(anniversary("2020-02-29", today))
        assertFalse(anniversary("2023-02-29", today))
        assertFalse(anniversary("2024-02-29", today))
        assertFalse(anniversary("2028-02-29", today))
    }

    @Test
    fun chapterMustComeFromTheLocator() {
        assertNull(chapterName("bad locator"))
        assertEquals("Mar", chapterName("""{"title":" Mar "}"""))
    }

    @Test
    fun formattingKeepsTheSelection() {
        val field = wrapSelection(TextFieldValue("El mar", TextRange(6, 3)), "**")
        assertEquals("El **mar**", field.text)
        assertEquals("El mar", previewReflection(field.text).text)
        assertEquals(TextRange(5, 8), field.selection)
    }

    @Test
    fun editableDocumentEscapesControlsAndUnicode() {
        assertTrue(editableText("{ñ}\\\n").contains("\\{\\u241?\\}\\\\\\par"))
    }

    @Test
    fun recentSelectionIsBoundedOnLargeShelves() {
        val books = (1..10_000).toList()
        assertEquals(listOf(9999, 9998, 9997), recentItems(books) { if (it == 10000) null else it.toLong() }.take(3))
    }
}
