package pe.lee.app.ui.library

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ComicArchiveTest {
    @get:Rule
    val cache = TemporaryFolder()

    private fun archive(vararg names: String): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            names.forEach {
                zip.putNextEntry(ZipEntry(it))
                zip.write(it.toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    @Test
    fun ordersImagesNumericallyWithoutExtractingPaths() {
        val data = archive("10.JPG", "2.png", "1.webp", "info.xml", "__MACOSX/._1.jpg")
        val book = openComic(data.inputStream(), cache.root)
        assertEquals(listOf("1.webp", "2.png", "10.JPG"), book.pages)
        assertEquals("2.png", book.page(1).decodeToString())
        assertEquals(1, cache.root.listFiles()?.size)
    }

    @Test
    fun removesUnusableFiles() {
        for (data in listOf(archive("info.xml"), byteArrayOf(0))) {
            assertTrue(runCatching { openComic(data.inputStream(), cache.root) }.isFailure)
            assertTrue(cache.root.listFiles().orEmpty().isEmpty())
        }
    }

    @Test
    fun rejectsOversizeBeforeWritingBeyondLimit() {
        val output = ByteArrayOutputStream()
        assertTrue(runCatching { "1234".byteInputStream().copyComicBytes(output, 3) }.isFailure)
        assertTrue(output.size() <= 3)
    }
}
