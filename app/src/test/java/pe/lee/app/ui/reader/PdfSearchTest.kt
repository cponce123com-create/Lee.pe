package pe.lee.app.ui.reader

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfSearchTest {
    private fun page(index: Int, size: Int) = PdfPageMatches(true, List(size) { PdfSearchResult(index, "word", emptyList()) })

    @Test
    fun blankQueryNeverTouchesTheRenderer() = runBlocking {
        val result = collectPdfMatches(20, "  ") { _, _ -> error("Unexpected page read") }
        assertEquals(PdfSearchStatus.EMPTY, result.status)
    }

    @Test
    fun distinguishesScansFromTextWithoutMatches() = runBlocking {
        val scan = collectPdfMatches(2, "luna") { _, _ -> PdfPageMatches(false, emptyList()) }
        val mixed = collectPdfMatches(2, "luna") { index, _ -> PdfPageMatches(index == 0, emptyList()) }
        assertEquals(PdfSearchStatus.NO_TEXT, scan.status)
        assertEquals(PdfSearchStatus.NOT_FOUND, mixed.status)
    }

    @Test
    fun stopsAtLimitAndPassesOnlyTheRemainingBudget() = runBlocking {
        val budgets = mutableListOf<Int>()
        val outcome = collectPdfMatches(20_000, "word") { index, remaining ->
            budgets.add(remaining)
            page(index, 75)
        }
        assertEquals(listOf(100, 25), budgets)
        assertEquals(100, outcome.results.size)
        assertEquals(0, outcome.results[74].pageIndex)
        assertEquals(1, outcome.results[75].pageIndex)
        assertEquals(PdfSearchStatus.LIMITED, outcome.status)
    }

    @Test
    fun preservesReadingOrderAcrossPages() = runBlocking {
        val outcome = collectPdfMatches(3, "word") { index, _ -> page(index, index) }
        assertEquals(listOf(1, 2, 2), outcome.results.map { it.pageIndex })
        assertEquals(PdfSearchStatus.FOUND, outcome.status)
    }

    @Test
    fun cancellationDuringPageReadPreventsFurtherWork() {
        val pages = mutableListOf<Int>()
        assertThrows(CancellationException::class.java) {
            runBlocking {
                async {
                    collectPdfMatches(10, "word") { index, _ ->
                        pages.add(index)
                        cancel()
                        page(index, 1)
                    }
                }.await()
            }
        }
        assertEquals(listOf(0), pages)
    }

    @Test
    fun invalidOffsetsFallBackToQuery() {
        assertEquals("luna", pdfSearchSnippet("texto", -1, "luna"))
        assertEquals("luna", pdfSearchSnippet("texto", 5, "luna"))
        assertEquals("luna azul", pdfSearchSnippet("  luna azul ", 2, "luna"))
    }

    @Test
    fun snippetEdgesKeepSurrogatePairsIntact() {
        val prefix = "a".repeat(44)
        val suffix = "b".repeat(74)
        val text = "x🌙" + prefix + "luna" + suffix + "🌙y"
        val snippet = pdfSearchSnippet(text, text.indexOf("luna"), "luna")
        assertEquals("…🌙" + prefix + "luna" + suffix + "🌙…", snippet)
    }

    @Test
    fun boundsAreClippedAndEmptyOrInvalidAreasAreSkipped() {
        assertEquals(PdfNormalizedRect(0f, 0.5f, 1f, 1f), pdfSearchBounds(-5f, 20f, 45f, 60f, 40, 40))
        assertNull(pdfSearchBounds(0f, 0f, 1f, 1f, 0, 10))
        assertNull(pdfSearchBounds(0f, 0f, 1f, 1f, 10, -1))
        assertNull(pdfSearchBounds(0f, 2f, 1f, 1f, 10, 10))
        assertNull(pdfSearchBounds(Float.NaN, 0f, 1f, 1f, 10, 10))
        assertNull(pdfSearchBounds(12f, 0f, 14f, 1f, 10, 10))
    }
}
