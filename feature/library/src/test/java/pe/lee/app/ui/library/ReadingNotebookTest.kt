package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun vocabularyUsesExplicitTagAndKeepsRegularNotesSeparate() {
        assertTrue(NotebookFilter.VOCABULARY.includes(note.copy(noteText = "#vocabulario\nárbol")))
        assertFalse(NotebookFilter.VOCABULARY.includes(note))
        assertTrue(NotebookFilter.UNDERLINES.includes(note.copy(kind = "UNDERLINE")))
    }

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
    fun dailyQuoteIsStableAcrossEditsAndExcludesEmptyBookmarks() {
        val other = note.copy(id = "two")
        val empty = note.copy(id = "three", selectedText = null)
        val entries = listOf(other, empty, note)
        assertEquals(note, dailyPassage(entries, 0L) { it })
        assertEquals(other, dailyPassage(entries.reversed(), 1L) { it })
        assertEquals(note, dailyPassage(entries, 2L) { it })
        assertNull(dailyPassage(listOf(empty), 0L) { it })
    }

    @Test
    fun filteringCombinesAllWordsAndCategoryWithoutRepeatingEntries() {
        val entries = listOf(note, note.copy(id = "two", noteText = null))
        fun search(query: String, filter: NotebookFilter) =
            findPassages(entries, query, filter, { it }, { notebookText("Perú", "PDF", it) })
        assertEquals(entries, search("", NotebookFilter.ALL))
        assertEquals(entries, search("PERU arbol peru", NotebookFilter.CITATIONS))
        assertEquals(listOf(note), search("revisar", NotebookFilter.NOTES))
        assertTrue(search("privado", NotebookFilter.ALL).isEmpty())
    }

    @Test
    fun unassignedFilterDoesNotIncludeBooksOnOtherShelves() {
        assertTrue(matchesCatalogFilter("PDF", 0f, false, false, emptyList(), null, LibraryFilter.UNASSIGNED))
        assertFalse(matchesCatalogFilter("PDF", 0f, false, false, listOf("Arte"), null, LibraryFilter.UNASSIGNED))
    }

    @Test
    fun plainTextPreservesUnicodeAndRejectsInvalidFiles() {
        val text = "a".repeat(2047) + "📖 Perú"
        val blocks = readPlainText(("\uFEFF" + text).byteInputStream())
        assertEquals(text, blocks.joinToString(""))
        assertFalse(blocks.first().last().isHighSurrogate())
        assertTrue(runCatching { readPlainText(byteArrayOf(-1).inputStream()) }.isFailure)
        assertTrue(runCatching { readPlainText("a".repeat(1048577).byteInputStream()) }.isFailure)
    }

    @Test
    fun shareOnlyVisibleFields() {
        assertEquals("Libro\n\n«El árbol»\n\nRevisar mañana", passageText("Libro", note))
        assertNull(passageText("Libro", note.copy(selectedText = null, noteText = null)))
    }
}
