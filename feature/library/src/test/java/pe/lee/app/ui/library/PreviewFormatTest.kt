package pe.lee.app.ui.library

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewFormatTest {
    @Test
    fun palmSupportsOverlappingReferencesAndSpaces() {
        assertEquals("aaaa x", unpackPalm(byteArrayOf(97, -128, 8, -8), 6).decodeToString())
        assertTrue(runCatching { unpackPalm(byteArrayOf(-128, 8), 3) }.isFailure)
        assertTrue(runCatching { unpackPalm(byteArrayOf(4, 1), 4) }.isFailure)
    }

    @Test
    fun rawMobiHasBoundedTextAndRejectsEncryption() {
        val book = ByteBuffer.allocate(203)
        book.position(60)
        book.put("BOOKMOBI".toByteArray())
        book.putShort(76, 2).putInt(78, 100).putInt(86, 200)
        book.putShort(100, 1).putInt(104, 3).putShort(108, 1)
        book.position(116)
        book.put("MOBI".toByteArray())
        book.putInt(128, 65001)
        book.position(200)
        book.put("sol".toByteArray())
        assertTrue(isPalm(book.array()))
        assertEquals("sol", palmText(book.array()))
        book.putShort(112, 1)
        assertTrue(runCatching { palmText(book.array()) }.isFailure)
    }

    @Test
    fun catalogOnlyOpensAbsoluteHttpsWithoutCredentials() {
        assertEquals("books.example", acquisitionHost("https://books.example/book.epub"))
        assertNull(acquisitionHost("https://books.example@elsewhere.example"))
        assertNull(acquisitionHost("file:///tmp/book"))
        assertNull(acquisitionHost("/book"))
    }
}
