package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test
import pe.lee.core.domain.LocalTextLimits

class PdfOcrTest {
    @Test
    fun preservesParagraphsAndAccents() {
        val text = "Página uno\n\nEl Perú"
        assertEquals(text, ocrExcerpt(text))
    }

    @Test
    fun doesNotCutInsideASurrogatePair() {
        val prefix = "a".repeat(LocalTextLimits.ANNOTATION_TEXT - 1)
        assertEquals(prefix, ocrExcerpt(prefix + "📖 final"))
    }
}
