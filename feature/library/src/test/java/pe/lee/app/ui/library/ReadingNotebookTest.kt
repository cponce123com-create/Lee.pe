package pe.lee.app.ui.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.core.domain.ReaderAnnotation

class ReadingNotebookTest {
    private val note = ReaderAnnotation(
        id = "one",
        bookUri = "content://private",
        kind = "HIGHLIGHT",
        locatorJson = "chapter.xhtml",
        selectedText = "El árbol",
        noteText = "Revisar mañana",
        createdAt = 1L,
    )

    @Test
    fun searchAcrossFieldsIgnoresAccentsButNeverIndexesPrivatePaths() {
        val text = notebookText("García", "EPUB", note)
        assertTrue(matchesNormalizedLibraryQuery(text, normalizedLibraryText("Árbol garcia mañana")))
        assertFalse(matchesNormalizedLibraryQuery(text, "private"))
        assertFalse(matchesNormalizedLibraryQuery(text, "chapter"))
    }

    @Test
    fun annotatedQuoteAppearsUnderBothFilters() {
        assertTrue(NotebookFilter.NOTES.includes(note))
        assertTrue(NotebookFilter.CITATIONS.includes(note))
        assertFalse(NotebookFilter.MARKS.includes(note))
        val bookmark = note.copy(kind = "BOOKMARK", selectedText = " ", noteText = null)
        assertTrue(NotebookFilter.MARKS.includes(bookmark))
        assertFalse(NotebookFilter.NOTES.includes(bookmark))
        assertFalse(NotebookFilter.CITATIONS.includes(bookmark))
    }

    @Test
    fun unassignedFilterDoesNotIncludeBooksOnOtherShelves() {
        assertTrue(matchesCatalogFilter("PDF", 0f, false, false, emptyList(), null, LibraryFilter.UNASSIGNED))
        assertFalse(matchesCatalogFilter("PDF", 0f, false, false, listOf("Arte"), null, LibraryFilter.UNASSIGNED))
    }
}
