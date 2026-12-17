package pe.lee.app.ui.library

import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineCatalogTest {
    private val base = URI("https://books.example/opds/page")
    private val free = """{"kind":"Libro","id":"A-1","title":"Luz","author":{"name":"Ana"},"cents":0}"""

    private fun page(items: String, total: Int = 1) = """{"works":[$items],"pagination":{"page":1,"total":$total}}"""

    @Test
    fun onlyFreeBooksGetDirectEditions() {
        val paid = free.replace(":0", ":2500").replace("A-1", "paid")
        val unknown = free.replace(":0", ":null").replace("A-1", "unknown")
        val result = editorialPage(page("$free,$paid,$unknown", 13), 1)
        assertTrue(result.more)
        assertEquals(CatalogLink("Luz · Ana", "$EDITORIAL/obra/A-1", "A-1", "Ana"), result.books.first())
        assertNull(result.books[1].freeEdition)
        assertNull(result.books[2].freeEdition)
        assertEquals("$EDITORIAL/api/epub/A-1", editionUrl("A-1", "epub"))
        assertEquals("$EDITORIAL/api/pdf/A-1", editionUrl("A-1", "pdf"))
        assertThrows(IllegalArgumentException::class.java) { editionUrl("A-1", "other") }
        assertThrows(IllegalArgumentException::class.java) { editionUrl("../abc", "pdf") }
    }

    @Test
    fun filtersMalformedAndNonBookRecords() {
        val rows = listOf(free.replace("Libro", "Ensayo"), free.replace("A-1", "../other"), free.replace("Luz", " "), "{}")
        val result = editorialPage(page(rows.joinToString(","), 12), 1)
        assertTrue(result.books.isEmpty())
        assertFalse(result.more)
        assertThrows(IllegalArgumentException::class.java) { editorialPage(page(free), 2) }
    }

    @Test
    fun redirectRequiresHttpsAndTheOriginalHost() {
        assertEquals(base, catalogAddress("  $base "))
        assertEquals(URI("https://books.example/next"), nextAddress(base, "/next"))
        assertEquals(URI("https://books.example/opds/next"), nextAddress(base, "next"))
        for (bad in listOf("http://books.example", "//other.example", "https://user@books.example", "#ref", "https://books.example:99")) {
            assertTrue(runCatching { nextAddress(base, bad) }.isFailure)
        }
        assertTrue(runCatching { catalogAddress("https://books.example/" + "a".repeat(2048)) }.isFailure)
        assertTrue(runCatching { nextAddress(base, "") }.isFailure)
    }

    @Test
    fun remoteFeedResolvesRelativeLinksWhileLocalFeedDoesNot() {
        val link = """{"rel":"http://opds-spec.org/acquisition","href":"novela.epub"}"""
        val feed = """{"publications":[{"metadata":{"title":"Libro"},"links":[$link]}]}"""
        assertEquals("https://books.example/opds/novela.epub", parseCatalog(feed, base).single().url)
        assertTrue(runCatching { parseCatalog(feed) }.isFailure)
        assertNull(resolveLink(base, "http://books.example"))
        assertNull(resolveLink(base, null))
        assertNull(resolveLink(base, "bad space"))
    }

    @Test
    fun streamLimitRejectsEmptyAndOversizedResponses() {
        val buffer = ByteArrayOutputStream()
        copyEdition("hola".byteInputStream(), buffer, 4)
        assertEquals("hola", buffer.toString("UTF-8"))
        assertThrows(IllegalArgumentException::class.java) { copyEdition("".byteInputStream(), buffer) }
        assertThrows(IllegalArgumentException::class.java) { copyEdition("grande".byteInputStream(), buffer, 5) }
    }

    @Test
    fun rejectsHtmlAndNonBookArchives() {
        val file = Files.createTempFile("edition", ".tmp").toFile()
        try {
            file.writeText("<html>")
            assertTrue(runCatching { verifyEdition(file, "pdf") }.isFailure)
            file.writeText("%PDF-1.7")
            verifyEdition(file, "pdf")
            ZipOutputStream(file.outputStream()).use { it.putNextEntry(ZipEntry("other")) }
            assertTrue(runCatching { verifyEdition(file, "epub") }.isFailure)
            ZipOutputStream(file.outputStream()).use { it.putNextEntry(ZipEntry("META-INF/container.xml")) }
            verifyEdition(file, "epub")
            assertTrue(runCatching { verifyEdition(file, "zip") }.isFailure)
        } finally {
            file.delete()
        }
    }
}
