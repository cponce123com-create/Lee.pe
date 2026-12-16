package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WritingHandoffTest {
    @Test
    fun sendsOnlyTheHttpsOriginToTheDedicatedReceiver() {
        val expected = "https://example.org/leepe"
        assertEquals(expected, writingReceiver("https://example.org"))
        assertEquals(expected, writingReceiver("https://example.org/books/new"))
        assertEquals(expected, writingReceiver(expected))
        assertNull(writingReceiver("https://example.org/leepe?text=private"))
        assertNull(writingReceiver("https://trusted.example@invalid.example/"))
    }

    @Test
    fun keepsOnlyPlainHttpsEditorAddresses() {
        val editor = "https://editor.example.org/nuevo"
        assertEquals(editor, writingAddress(" $editor "))
        assertNull(writingAddress("http://editor.example.org"))
        assertNull(writingAddress("https://user@editor.example.org"))
        assertNull(writingAddress("https://editor.example.org/?token=private"))
        assertNull(writingAddress("https://editor.example.org/#private"))
        assertNull(writingAddress("file:///private"))
        assertNull(writingAddress("https://editor.example.org/%2E%2E"))
    }
}
