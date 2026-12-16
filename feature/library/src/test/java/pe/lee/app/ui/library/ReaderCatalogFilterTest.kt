package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderCatalogFilterTest {
    private fun matches(filter: LibraryFilter, format: String, progress: Float, collection: String? = null) = matchesCatalogFilter(
        format = format,
        readProgress = progress,
        isFavorite = true,
        hasOfflineCopy = true,
        collectionNames = listOf("Perú", "Ensayo"),
        selectedCollection = collection,
        filter = filter,
    )

    @Test
    fun finishingShelfIncludesOnlyUnfinishedBooksFromEightyPercent() {
        assertTrue(matches(LibraryFilter.ALMOST_DONE, "EPUB", .8f))
        assertTrue(matches(LibraryFilter.ALMOST_DONE, "PDF", .99f))
        assertFalse(matches(LibraryFilter.ALMOST_DONE, "PDF", 1f))
        assertFalse(matches(LibraryFilter.ALMOST_DONE, "EPUB", .79f))
        assertFalse(matches(LibraryFilter.ALMOST_DONE, "Audio", .9f))
    }

    @Test
    fun epubAndPdfMoveThroughExactlyOneReadingStatus() {
        val statuses = listOf(LibraryFilter.TO_READ, LibraryFilter.IN_PROGRESS, LibraryFilter.COMPLETED)
        for (format in listOf("EPUB", "PDF")) {
            for ((index, fraction) in listOf(0f, 0.5f, 1f).withIndex()) {
                assertEquals(statuses[index], statuses.single { matches(it, format, fraction) })
            }
        }
    }

    @Test
    fun audioDoesNotEnterDocumentReadingQueue() {
        for (filter in listOf(LibraryFilter.TO_READ, LibraryFilter.IN_PROGRESS, LibraryFilter.COMPLETED)) {
            assertFalse(matches(filter, "Audio", 0f))
            assertFalse(matches(filter, "Audio", 0.5f))
            assertFalse(matches(filter, "Audio", 1f))
        }
        assertTrue(matches(LibraryFilter.AUDIO, "Audio", 0f))
    }

    @Test
    fun secondaryShelfAndOfflineFiltersAreRespected() {
        assertTrue(matches(LibraryFilter.PDF, "PDF", 0f, "Ensayo"))
        assertFalse(matches(LibraryFilter.EPUB, "PDF", 0f, "Ensayo"))
        assertTrue(matches(LibraryFilter.OFFLINE_COPY, "PDF", 0f, "Perú"))
        assertTrue(matches(LibraryFilter.FAVORITES, "EPUB", 1f, "Ensayo"))
        for (filter in LibraryFilter.entries) assertFalse(matches(filter, "PDF", 0f, "Other"))
    }
}
