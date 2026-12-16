package pe.lee.app.ui.reader

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.core.domain.ReaderAnnotation
import pe.lee.core.domain.ReaderAnnotationRepository
import pe.lee.core.domain.ReaderBook
import pe.lee.core.domain.ReaderBookRepository

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderPersistenceTest {
    @Test
    fun bothReadersKeepIndependentPositionsAndFollowOnlyTheirOwnAnnotations() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = Store()
        val epub = EpubReaderViewModel(store, store)
        val pdf = PdfReaderViewModel(store, store)
        try {
            epub.openBook("epub")
            pdf.openBook("pdf")
            epub.markOpened("epub", 10)
            pdf.markOpened("pdf", 20)
            assertEquals(10L, epub.findBook("epub")?.lastOpenedAt)
            assertEquals(20L, pdf.findBook("pdf")?.lastOpenedAt)
            epub.saveProgress("epub", "text.xhtml#two", .5f, 30)
            pdf.saveProgress("pdf", 7, .75f, 40)
            assertEquals("text.xhtml#two", epub.findBook("epub")?.epubLocator)
            assertEquals(7, pdf.findBook("pdf")?.pdfPageIndex)
            val mark = ReaderAnnotation("a", "epub", "HIGHLIGHT", "text.xhtml#two", createdAt = 1)
            epub.saveAnnotation(mark)
            pdf.saveAnnotation(mark.copy(id = "b", bookUri = "pdf", locatorJson = pdfPageLocator(7)))
            epub.updateAnnotationNote("a", "Cita", 2)
            pdf.updateAnnotationNote("b", "Página", 3)
            epub.updateAnnotationColor("a", 1, 4)
            pdf.updateAnnotationColor("b", 2, 5)
            assertEquals("Cita", epub.annotationState.first { it.isNotEmpty() }.single().noteText)
            assertEquals("Página", pdf.annotationState.first { it.isNotEmpty() }.single().noteText)
            assertEquals(1, epub.annotationState.value.single().colorArgb)
            assertEquals(2, pdf.annotationState.value.single().colorArgb)
            epub.deleteAnnotation("a")
            epub.annotationState.first { it.isEmpty() }
            assertEquals("b", store.observeNotebook().first().single().id)
            pdf.deleteAnnotation("b")
            pdf.annotationState.first { it.isEmpty() }
            assertTrue(store.observeNotebook().first().isEmpty())
        } finally {
            epub.viewModelScope.cancel()
            pdf.viewModelScope.cancel()
            testScheduler.runCurrent()
            Dispatchers.resetMain()
        }
    }

    private class Store :
        ReaderBookRepository,
        ReaderAnnotationRepository {
        val books = listOf("epub", "pdf").associateWith { ReaderBook(it, it, it, it.uppercase(), 0f, null, 0) }.toMutableMap()
        val marks = MutableStateFlow(emptyList<ReaderAnnotation>())

        override suspend fun findReaderBook(uri: String) = books[uri]
        override suspend fun markOpened(uri: String, at: Long) {
            books[uri] = books.getValue(uri).copy(lastOpenedAt = at)
        }
        override suspend fun saveEpubProgress(uri: String, locator: String, progress: Float, at: Long) {
            books[uri] = books.getValue(uri).copy(epubLocator = locator, readProgress = progress, lastOpenedAt = at)
        }
        override suspend fun savePdfProgress(uri: String, page: Int, progress: Float, at: Long) {
            books[uri] = books.getValue(uri).copy(pdfPageIndex = page, readProgress = progress, lastOpenedAt = at)
        }
        override fun observeNotebook() = marks
        override fun observeReaderAnnotations(bookUri: String) = marks.map { rows -> rows.filter { it.bookUri == bookUri } }
        override suspend fun getReaderAnnotations(bookUri: String) = observeReaderAnnotations(bookUri).first()
        override suspend fun saveReaderAnnotation(annotation: ReaderAnnotation) {
            marks.value = marks.value + annotation
        }
        override suspend fun updateReaderAnnotationNote(id: String, note: String?, at: Long) {
            marks.value = marks.value.map { if (it.id == id) it.copy(noteText = note, updatedAt = at) else it }
        }
        override suspend fun updateReaderAnnotationColor(id: String, color: Int, at: Long) {
            marks.value = marks.value.map { if (it.id == id) it.copy(colorArgb = color, updatedAt = at) else it }
        }
        override suspend fun deleteReaderAnnotation(id: String) {
            marks.value = marks.value.filterNot { it.id == id }
        }
    }
}
