package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WritingHandoffTest {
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
