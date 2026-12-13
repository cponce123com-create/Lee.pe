package pe.lee.app.ui.reader

import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import pe.lee.app.R
import pe.lee.core.domain.StorageException

class PdfRecoveryTest {
    @Test
    fun copyBudgetFailureReachesTheSpaceMessage() {
        val failure = assertThrows(StorageException::class.java) {
            runBlocking { copyPdfBytes(byteArrayOf(1, 2).inputStream(), ByteArrayOutputStream(), 1L) }
        }
        assertEquals(StorageException.Reason.INSUFFICIENT_SPACE, failure.reason)
        assertEquals(R.string.pdf_open_no_space, pdfOpenFailureMessage(IOException(failure)))
    }

    @Test
    fun permissionFailureWinsOverMissingDocument() {
        val error = FileNotFoundException().apply { initCause(SecurityException()) }
        assertEquals(R.string.epub_permission_lost, pdfOpenFailureMessage(error))
    }

    @Test
    fun distinguishesMissingDocumentUnavailableSourceAndInvalidPdf() {
        assertEquals(R.string.epub_file_unavailable, pdfOpenFailureMessage(IOException(FileNotFoundException())))
        val source = StorageException(StorageException.Reason.SOURCE_UNAVAILABLE)
        assertEquals(R.string.pdf_open_read_failed, pdfOpenFailureMessage(source))
        assertEquals(R.string.pdf_open_failed, pdfOpenFailureMessage(IOException()))
    }

    @Test
    fun successfulAllocationKeepsRequestedResolution() {
        val requested = PdfBitmapSize(1200, 800)
        assertEquals(requested, withPdfMemoryFallback(requested) { it })
    }

    @Test
    fun allocationPressureRetriesAtQuarterPixelCount() {
        val sizes = mutableListOf<PdfBitmapSize>()
        val requested = PdfBitmapSize(1200, 800)
        val result = withPdfMemoryFallback(requested) {
            sizes.add(it)
            if (it == requested) throw OutOfMemoryError()
            it
        }
        assertEquals(PdfBitmapSize(600, 400), result)
        assertEquals(listOf(requested, result), sizes)
    }

    @Test
    fun narrowPagesRetainAtLeastOnePixel() {
        val result = withPdfMemoryFallback(PdfBitmapSize(1, 101)) {
            if (it.height > 50) throw OutOfMemoryError()
            it
        }
        assertEquals(PdfBitmapSize(1, 50), result)
    }

    @Test
    fun repeatedPressureIsBoundedAndBecomesRecoverable() {
        var attempts = 0
        val failure = OutOfMemoryError()
        val error = assertThrows(IOException::class.java) {
            withPdfMemoryFallback<Unit>(PdfBitmapSize(300, 200)) {
                attempts++
                throw failure
            }
        }
        assertSame(failure, error.cause)
        assertEquals(2, attempts)
    }

    @Test
    fun cancellationDoesNotDrawAgain() {
        var attempts = 0
        assertThrows(CancellationException::class.java) {
            withPdfMemoryFallback<Unit>(PdfBitmapSize(300, 200)) {
                attempts++
                throw CancellationException()
            }
        }
        assertEquals(1, attempts)
    }
}
