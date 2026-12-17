package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pe.lee.core.domain.ReaderAnnotation

class BookIdentityTest {
    @Test
    fun fileNamesYieldToMetadataButEditedTitlesSurvive() {
        val name = "los-guardianes-de-huagapo"
        val file = "$name.epub"
        val title = "Los guardianes de Huagapo"
        assertEquals(title to "Autor", bookIdentity(name, file, title, "Autor"))
        assertEquals("Mi edición" to "Autor", bookIdentity("Mi edición", file, title, "Autor"))
        assertEquals("Los guardianes de huagapo" to null, bookIdentity(name, file, null, null))
        assertEquals("Luz" to "Ana", bookIdentity("Luz — Ana", null, "Luz", "Ana"))
        assertEquals("Luz - sombra" to null, bookIdentity("Luz - sombra", null, null, null))
    }

    @Test
    fun onlyGlobalProgressIsDisplayedAsABookPercentage() {
        assertEquals(42, passagePercent("""{"locations":{"totalProgression":0.421}}"""))
        assertEquals(0, passagePercent("""{"locations":{"totalProgression":0}}"""))
        assertNull(passagePercent("""{"locations":{"progression":0.9}}"""))
        assertNull(passagePercent("""{"locations":{"totalProgression":4}}"""))
        assertNull(passagePercent("invalid"))
    }

    @Test
    fun threadIgnoresBlankAndUnreachablePassages() {
        val locator = """{"href":"chapter.xhtml","type":"application/xhtml+xml"}"""
        val note = ReaderAnnotation("1", "uri", "NOTE", locator, noteText = "Mi idea", createdAt = 10)
        val quote = note.copy(id = "2", selectedText = "Texto", noteText = null, updatedAt = 20)
        val missing = note.copy(id = "3", locatorJson = "", updatedAt = 30)
        val empty = note.copy(id = "4", noteText = " ", updatedAt = 40)
        assertEquals(quote, latestThread(listOf(note, missing, quote, empty)))
        assertNull(latestThread(listOf(missing, empty, note.copy(locatorJson = "{}"))))
        val pdf = note.copy(locatorJson = """{"format":"pdf-page","pageIndex":0}""")
        assertEquals(pdf, latestThread(listOf(pdf)))
    }
}
