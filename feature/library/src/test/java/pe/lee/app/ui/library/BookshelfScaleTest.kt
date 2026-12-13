package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfScaleTest {
    @Test(timeout = 15_000)
    fun automaticAndIncrementalLayoutsHandleTwentyThousandBooks() {
        val ids = List(20_000) { "book-$it" }
        val automatic = BookshelfLayout.automatic(ids)
        val incremental = BookshelfLayout.automatic(ids.take(10_000)).reconcile(ids)
        assertEquals(ids, automatic.books.map { it.bookId })
        assertEquals(ids, incremental.books.map { it.bookId })
        assertEquals(4_000, automatic.shelfCount())
        assertEquals(4_000, incremental.shelfCount())
        assertEquals(BookOrientation.STACKED, incremental.books[2].orientation)
        assertEquals(BookOrientation.UPRIGHT, incremental.books.last().orientation)
        assertEquals(incremental, incremental.reconcile(ids))
    }

    @Test
    fun repeatedAndHiddenIdsDoNotTakeSlots() {
        val ids = listOf("a", "a", "b", "c", "c")
        val automatic = BookshelfLayout.automatic(ids)
        assertEquals(listOf("a", "b", "c"), automatic.books.map { it.bookId })
        val layout = automatic.copy(hiddenBookIds = setOf("b", "gone")).reconcile(ids + listOf("d", "d"))
        assertEquals(setOf("b"), layout.hiddenBookIds)
        assertEquals(listOf("a", "c", "d"), layout.books.map { it.bookId })
        assertEquals(listOf(0, 1, 2), layout.books.map { it.order })
        assertEquals(BookOrientation.STACKED, layout.books[1].orientation)
    }

    @Test
    fun finalShelfAcceptsOverflowWithoutLosingDecorations() {
        val layout = BookshelfLayout(
            books = listOf(BookshelfBookPlacement("a", 4095, 4, BookOrientation.STACKED)),
            decorations = listOf(ShelfDecoration("plant", ShelfDecorationType.PLANT, 4095, 0)),
        ).reconcile(listOf("a", "b", "c"))
        assertEquals(4096, layout.shelfCount())
        assertEquals(listOf(1, 2, 3), layout.books.map { it.order })
        assertEquals("plant", layout.decorations.single().id)
        assertEquals(null, layout.nextEmptyShelfIndex())
    }

    @Test
    fun scanBoundsPendingFoldersAndIgnoresCycles() {
        val queue = ScanFolderQueue("root", limit = 2_000, maxDepth = 16)
        assertEquals("root" to 0, queue.removeFirst())
        repeat(20_000) { assertEquals(it < 1_999, queue.offer("child-$it", 1)) }
        assertTrue(queue.offer("root", 2))
        assertTrue(queue.offer("child-0", 2))
        assertEquals(1, queue.visited)
        repeat(1_999) { assertEquals("child-$it" to 1, queue.removeFirst()) }
        assertEquals(2_000, queue.visited)
        assertFalse(queue.isNotEmpty())
    }

    @Test
    fun depthRejectionDoesNotExcludeShallowerPath() {
        val queue = ScanFolderQueue("root", limit = 2, maxDepth = 1)
        assertFalse(queue.offer("book", 2))
        assertTrue(queue.offer("book", 1))
    }
}
