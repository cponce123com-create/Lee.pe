package pe.lee.app.ui.reader

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pe.lee.core.domain.ReaderBook

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderCheckpointsTest {
    private val book = ReaderBook("id", "uri", "title", "PDF", 0f, null, 0)

    @Test
    fun oldPdfBookmarksRemainUsableWithoutMisreadingEpubLocations() {
        assertEquals(2, notebookPdfPage("""{"pageIndex":2}""", 3))
        assertNull(notebookPdfPage("""{"href":"old.xhtml","pageIndex":1}""", 3))
        assertNull(notebookPdfPage("""{"format":null,"pageIndex":1}""", 3))
        assertNull(notebookPdfPage("""{"pageIndex":"2"}""", 3))
        assertNull(notebookPdfPage("""{"pageIndex":5}""", 2))
    }

    @Test
    fun brokenNotebookLinkAndRemovedChapterStillAllowLegacyRestoration() {
        val parsed = mutableListOf<String>()
        val result = resolveEpubLocation(
            listOf("broken", "deleted.xhtml", "deleted.xhtml", "last.xhtml#section", "unused"),
            listOf("last.xhtml"),
            parse = { raw ->
                parsed.add(raw)
                raw.takeUnless { it == "broken" }
            },
            href = { it },
        )
        assertEquals("last.xhtml#section", result)
        assertEquals(listOf("broken", "deleted.xhtml", "last.xhtml#section"), parsed)
    }

    @Test
    fun notebookLinksAcceptPageAndHighlightButRejectInvalidDestinations() {
        assertEquals(0, notebookPdfPage(pdfPageLocator(0), 3))
        assertEquals(2, notebookPdfPage(pdfTextLocator(2, emptyList()), 3))
        assertNull(notebookPdfPage(pdfPageLocator(3), 3))
        assertNull(notebookPdfPage(pdfPageLocator(-1), 3))
        assertNull(notebookPdfPage("""{"format":"pdf-page","pageIndex":1.5}""", 3))
        assertNull(notebookPdfPage("""{"href":"book.xhtml","pageIndex":1}""", 3))
        assertNull(notebookPdfPage("{", 3))
        assertNull(notebookPdfPage(null, 3))
    }

    @Test
    fun burstWritesFirstAndLastEvenIfReaderStaysOpen() = runTest {
        val writes = mutableListOf<Int>()
        val checkpoints = ReaderCheckpoints<Int>(this) { writes.add(it) }
        repeat(100) { checkpoints.offer(it) }
        assertEquals(listOf(0), writes)
        advanceUntilIdle()
        assertEquals(listOf(0, 99), writes)
    }

    @Test
    fun pauseFlushesLatestOnceAndResumeCanMoveBackward() = runTest {
        val writes = mutableListOf<String>()
        val checkpoints = ReaderCheckpoints<String>(this) { writes.add(it) }
        checkpoints.offer("a")
        checkpoints.offer("b")
        advanceTimeBy(1)
        checkpoints.flush()
        checkpoints.flush()
        assertEquals(listOf("a", "b"), writes)
        checkpoints.offer("b")
        checkpoints.offer("a")
        advanceUntilIdle()
        assertEquals(listOf("a", "b", "a"), writes)
    }

    @Test
    fun returningToOriginalPageDropsPendingIntermediatePosition() = runTest {
        val writes = mutableListOf<Int>()
        val checkpoints = ReaderCheckpoints<Int>(this) { writes.add(it) }
        listOf(1, 2, 1).forEach(checkpoints::offer)
        advanceUntilIdle()
        assertEquals(listOf(1), writes)
    }

    @Test
    fun savedFirstPageWinsOverStaleLegacyPage() {
        assertEquals(0, restoredPdfPage(book.copy(lastOpenedAt = 1L), 7, 10))
        assertEquals(2, restoredPdfPage(book.copy(pdfPageIndex = 2), 7, 10))
    }

    @Test
    fun onlyUninitializedBooksUseLegacyPage() {
        assertEquals(5, restoredPdfPage(book, 5, 10))
        assertEquals(3, restoredPdfPage(null, 3, 10))
    }

    @Test
    fun shorterReplacementDocumentClampsOldPage() {
        assertEquals(1, restoredPdfPage(book.copy(pdfPageIndex = 100), 0, 2))
        assertEquals(0, restoredPdfPage(null, -1, 2))
        assertEquals(0, restoredPdfPage(null, 1, 0))
    }

    @Test
    fun pdfProgressIsBoundedIncludingSinglePageDocuments() {
        assertEquals(0f, pdfProgress(0, 1), 0f)
        assertEquals(0f, pdfProgress(-1, 10), 0f)
        assertEquals(0.5f, pdfProgress(1, 3), 0f)
        assertEquals(1f, pdfProgress(99, 3), 0f)
    }

    private fun resolve(primary: String?, fallback: String?) = resolveEpubLocator(
        primary,
        fallback,
        listOf("one.xhtml", "two.xhtml#heading"),
        parse = { value -> value.also { require(it != "broken") } },
        href = { it },
    )

    @Test
    fun epubFragmentKeepsItsExactLocation() {
        assertEquals("one.xhtml#para", resolve("one.xhtml#para", "two.xhtml"))
        assertEquals("two.xhtml", resolve("two.xhtml", null))
    }

    @Test
    fun corruptOrObsoletePrimaryTriesLegacyLocation() {
        for (primary in listOf(null, "", "broken", "missing.xhtml", "#fragment")) {
            assertEquals("one.xhtml", resolve(primary, "one.xhtml"))
        }
    }

    @Test
    fun unrelatedEditionDoesNotReceiveInvalidLocator() {
        assertNull(resolve("old.xhtml", "broken"))
        assertNull(resolve(null, null))
    }
}
