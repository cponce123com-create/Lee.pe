package pe.lee.app.ui.library

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.core.domain.library.SearchBooksUseCase

class CatalogRankingTest {
    @Test
    fun largeRankingMatchesStableSortWithTiesAndExclusions() {
        val random = Random(42)
        val entries = List(20_000) { it to random.nextLong(100) }
        val expected = entries.filter { it.first % 3 != 0 }.sortedByDescending { it.second }.take(8)
        assertEquals(expected, recentItems(entries) { if (it.first % 3 == 0) null else it.second })
    }

    @Test
    fun equalTimestampsKeepFirstEightAndSkipIneligibleEntries() {
        val ids = (0..12).toList()
        assertEquals(ids.take(8), recentItems(ids) { 0L })
        assertTrue(recentItems(ids) { null }.isEmpty())
    }

    @Test
    fun searchFiltersCollectionsAndTermsWithoutReindexing() {
        var indexed = 0
        val search = SearchBooksUseCase(listOf("García PDF", "García EPUB", "Otro PDF")) {
            indexed++
            it
        }
        assertEquals(listOf("García PDF"), search.matching("garcia") { it.endsWith("PDF") })
        assertEquals(listOf("García EPUB"), search.matching("  ") { it.endsWith("EPUB") })
        assertEquals(listOf("Otro PDF"), search("PDF otro"))
        assertEquals(3, indexed)
    }

    @Test
    fun customOrderSkipsInvisibleAndAppendsUnplacedInInputOrder() {
        val layout = BookshelfLayout.automatic(listOf("a", "b", "c", "d", "e", "f"))
        val visible = listOf("f", "z", "d", "y", "a")
        assertEquals(listOf("a", "d", "f", "z", "y"), layout.orderVisible(visible) { it })
        assertTrue(layout.orderVisible(emptyList<String>()) { it }.isEmpty())
    }

    @Test
    fun placementOrderDoesNotDependOnSerializationOrder() {
        val layout = BookshelfLayout.automatic(listOf("a", "b", "c", "d", "e", "f"))
        val shuffled = layout.copy(books = layout.books.reversed())
        assertEquals(listOf("b", "d", "f"), shuffled.orderVisible(listOf("f", "b", "d")) { it })
    }
}
