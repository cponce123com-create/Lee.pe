package pe.lee.app.ui.reader

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import pe.lee.core.domain.LocalTextLimits
import pe.lee.core.domain.ReaderBook

class ReaderRecoveryTest {
    private val spine = listOf("new.xhtml#top", "last.xhtml")

    @Test
    fun invalidStoredPageUsesLegacyPageEvenAfterOpening() {
        val broken = ReaderBook("id", "uri", "title", "PDF", 0.2f, null, -1)
        assertEquals(3, restoredPdfPage(broken, 3, 9))
        assertEquals(1, restoredPdfPage(broken, Int.MAX_VALUE, 2))
    }

    @Test
    fun pageAndProgressStayWithinBoundsAcrossReplacements() {
        for (count in listOf(Int.MIN_VALUE, -1, 0, 1, 2, 100, Int.MAX_VALUE)) {
            for (page in listOf(Int.MIN_VALUE, -1, 0, 1, 3, Int.MAX_VALUE)) {
                val restored = restoredPdfPage(null, page, count)
                assertEquals(page.coerceIn(0, count.coerceAtLeast(1) - 1), restored)
                assertEquals(pdfProgress(restored, count), pdfProgress(page, count), 0f)
            }
        }
    }

    @Test
    fun rotationWrapsToQuarterTurns() {
        for (angle in listOf(Int.MIN_VALUE, -450, -90, 0, 45, 90, 180, 270, 360, 450, Int.MAX_VALUE)) {
            assertEquals(Math.floorMod(angle, 360) / 90 * 90, normalizedRotation(angle))
        }
    }

    @Test
    fun damagedLinkAccessFallsBackToTheOtherLocator() {
        val result = resolveEpubLocator("bad", "last.xhtml#note", spine, { it }) {
            require(it != "bad")
            it
        }
        assertEquals("last.xhtml#note", result)
    }

    @Test
    fun oversizedLocatorIsSkippedBeforeParsing() {
        val huge = "x".repeat(LocalTextLimits.LOCATOR_JSON + 1)
        val parsed = mutableListOf<String>()
        val result = resolveEpubLocator(huge, "new.xhtml", spine, { it.also(parsed::add) }, { it })
        assertEquals("new.xhtml", result)
        assertEquals(listOf("new.xhtml"), parsed)
    }

    @Test
    fun emptySpineDoesNotParseAndDuplicateLocationIsParsedOnce() {
        var count = 0
        val parse = { raw: String ->
            count++
            raw
        }
        assertNull(resolveEpubLocator("old", "old", emptyList(), parse) { it })
        assertEquals(0, count)
        assertNull(resolveEpubLocator("old", "old", spine, parse) { it })
        assertEquals(1, count)
    }

    @Test
    fun cancellationAndMemoryPressureNeverTriggerFallback() {
        for (failure in listOf(CancellationException(), OutOfMemoryError())) {
            assertThrows(failure.javaClass) {
                resolveEpubLocator("bad", "new.xhtml", spine, { if (it == "bad") throw failure else it }, { it })
            }
        }
    }
}
