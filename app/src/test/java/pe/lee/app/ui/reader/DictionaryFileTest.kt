package pe.lee.app.ui.reader

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionaryFileTest {
    private fun compressed(value: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(value.toByteArray()) }
        return bytes.toByteArray()
    }

    private fun inCache(block: suspend (File) -> Unit) {
        val root = Files.createTempDirectory("lee-dictionary").toFile()
        try {
            runBlocking { block(File(root, "cache")) }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun findsEveryRecordEvenWhenLastRowContainsMostOfTheBytes() = inCache { dir ->
        val text = "á📚".repeat(500)
        val data = compressed("arbol\tárbol\ttree\r\ncafe\tcafé\tcoffee\r\nzeta\tzeta\t$text")
        var opened = 0
        val repo = OfflineDictionaryRepository(dir) {
            opened++
            data.inputStream()
        }
        assertNull(repo.lookup(" "))
        assertNull(repo.lookup("x".repeat(161)))
        assertFalse(dir.exists())
        assertEquals(OfflineDictionaryEntry("café", listOf("coffee")), repo.lookup("CAFÉ"))
        assertEquals(OfflineDictionaryEntry("zeta", listOf(text)), repo.lookup("zeta"))
        assertEquals(OfflineDictionaryEntry("árbol", listOf("tree")), repo.lookup("árbol"))
        assertNull(repo.lookup("casa"))
        assertEquals(1, opened)
    }

    @Test
    fun limitsDefinitionsAndSkipsInvalidRows() = inCache { dir ->
        val many = (1..12).joinToString("\u001f")
        val bytes = compressed("a\ta\t$many\nb\tbroken\nc\tc\t \nd\td\tword\n")
        val repo = OfflineDictionaryRepository(dir) { bytes.inputStream() }
        assertEquals((1..8).map { it.toString() }, repo.lookup("a")?.definitions)
        assertNull(repo.lookup("b"))
        assertNull(repo.lookup("c"))
        assertEquals("d", repo.lookup("d")?.headword)
        assertNull(repo.lookup("zz"))
    }

    @Test
    fun failedExtractionLeavesNoPartialFilesAndCanRetry() = inCache { dir ->
        var bytes = byteArrayOf(0)
        val repo = OfflineDictionaryRepository(dir) { bytes.inputStream() }
        assertTrue(runCatching { repo.lookup("a") }.isFailure)
        assertTrue(dir.listFiles().orEmpty().isEmpty())
        bytes = compressed("")
        assertTrue(runCatching { repo.lookup("a") }.isFailure)
        assertTrue(dir.listFiles().orEmpty().isEmpty())
        bytes = compressed("a\ta\tone")
        assertEquals(listOf("one"), repo.lookup("a")?.definitions)
    }
}
