package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.core.domain.ReaderAnnotation

class PdfAnnotationTest {
    private val rect = PdfNormalizedRect(0.1f, 0.2f, 0.8f, 0.9f)
    private val highlight = ReaderAnnotation("id", "uri", "HIGHLIGHT", pdfTextLocator(1, listOf(rect)), createdAt = 1L)

    private fun pdfHighlightOverlays(entries: List<ReaderAnnotation>, page: Int) = pdfHighlightsByPage(entries)[page].orEmpty()

    @Test
    fun manyPagesAreIndexedWithoutMergingDuplicatesOrCoercingFractionalPages() {
        val entries = List(500) { highlight.copy(id = it.toString(), locatorJson = pdfTextLocator(it, listOf(rect))) }
        val invalid = highlight.copy(locatorJson = org.json.JSONObject(highlight.locatorJson).put("pageIndex", 1.5).toString())
        val pages = pdfHighlightsByPage(entries + invalid + highlight.copy(kind = "UNDERLINE"))
        assertEquals(500, pages.size)
        assertEquals(listOf(false, true), pages[1]?.map { it.underline })
        assertEquals(1, pages[499]?.size)
    }

    @Test
    fun highlightsRoundTripOnTheirOwnPageOnly() {
        assertEquals(PdfHighlightOverlay(rect, DEFAULT_PDF_HIGHLIGHT_COLOR), pdfHighlightOverlays(listOf(highlight), 1).single())
        assertTrue(pdfHighlightOverlays(listOf(highlight), 0).isEmpty())
    }

    @Test
    fun underlineKeepsColorAndClipsToPage() {
        val locator = pdfTextLocator(1, listOf(rect.copy(left = -1f, bottom = 2f)))
        val item = highlight.copy(kind = "UNDERLINE", colorArgb = 1, locatorJson = locator)
        assertEquals(PdfHighlightOverlay(rect.copy(left = 0f, bottom = 1f), 1, true), pdfHighlightOverlays(listOf(item), 1).single())
    }

    @Test
    fun malformedRectanglesDoNotHideValidNeighbors() {
        val locator = """{"pageIndex":1,"rects":[{},null,{"left":1,"top":0,"right":0,"bottom":1}]}"""
        val invalid = highlight.copy(locatorJson = locator)
        val collapsed = highlight.copy(locatorJson = pdfTextLocator(1, listOf(rect.copy(right = rect.left))))
        val items = listOf(invalid, collapsed, highlight, highlight.copy(locatorJson = "{"))
        assertEquals(listOf(rect), pdfHighlightOverlays(items, 1).map { it.rect })
    }

    @Test
    fun notesAndPageBookmarksHaveNoOverlays() {
        val items = listOf(highlight.copy(kind = "NOTE"), highlight.copy(locatorJson = pdfPageLocator(1)))
        assertTrue(pdfHighlightOverlays(items, 1).isEmpty())
    }

    @Test
    fun extremeAspectRatiosFitEvenATinyBudget() {
        assertEquals(PdfBitmapSize(1, 2), pdfBitmapSize(1, Int.MAX_VALUE, 100, maxPixels = 2L))
        assertEquals(PdfBitmapSize(2, 1), pdfBitmapSize(Int.MAX_VALUE, 1, Int.MAX_VALUE, maxPixels = 2L))
    }
}
