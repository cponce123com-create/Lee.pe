package pe.lee.app.ui.reader

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.app.R

class ReaderResourceTest {
    @Test
    fun offlineSuccessTransfersOwnershipAndNeverQueriesOriginal() = runBlocking {
        val calls = mutableListOf<String>()
        val resource = openReaderResource("original", "copy", { error("Already transferred") }) {
            calls.add(it)
            "publication"
        }
        assertEquals("publication", resource)
        assertEquals(listOf("copy"), calls)
    }

    @Test
    fun missingCorruptAndInaccessibleCopiesRecover() = runBlocking {
        for (failure in listOf(FileNotFoundException(), IOException(), SecurityException())) {
            val calls = mutableListOf<String>()
            val resource = openReaderResource("original", "copy", { error("Unexpected close") }) {
                calls.add(it)
                if (it == "copy") throw failure
                it
            }
            assertEquals("original", resource)
            assertEquals(listOf("copy", "original"), calls)
        }
    }

    @Test
    fun identicalOrAbsentCopyNeverRetriesOriginal() {
        for (copy in listOf("original", null)) {
            val calls = mutableListOf<String>()
            assertThrows(IOException::class.java) {
                runBlocking {
                    openReaderResource<String, String>("original", copy, {}) {
                        calls.add(it)
                        throw IOException()
                    }
                }
            }
            assertEquals(listOf("original"), calls)
        }
    }

    @Test
    fun originalPermissionFailureKeepsCauseAndReaderMessage() {
        val denied = SecurityException("original permission revoked")
        val error = assertThrows(SecurityException::class.java) {
            runBlocking {
                openReaderResource<String, String>("original", "copy", {}) {
                    if (it == "copy") throw IOException()
                    throw denied
                }
            }
        }
        // Coroutine stack recovery may wrap the same failure across the IO dispatcher.
        assertSame(denied, generateSequence<Throwable>(error) { it.cause }.last())
        assertEquals(R.string.epub_permission_lost, readerOpenFailureMessage(error))
    }

    @Test
    fun cancellationAndUnexpectedErrorsDoNotStartAnotherRead() {
        for (failure in listOf(CancellationException(), IllegalStateException())) {
            val calls = mutableListOf<String>()
            val error = assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    openReaderResource<String, String>("original", "copy", {}) {
                        calls.add(it)
                        throw failure
                    }
                }
            }
            assertEquals(failure.javaClass, error.javaClass)
            assertEquals(listOf("copy"), calls)
        }
    }

    @Test
    fun cancellationDuringAcquisitionReleasesResultExactlyOnce() {
        val closed = mutableListOf<String>()
        assertThrows(CancellationException::class.java) {
            runBlocking {
                openReaderResource("original", "copy", { resource: String -> closed.add(resource) }) {
                    currentCoroutineContext().cancel()
                    "handle"
                }
            }
        }
        assertEquals(listOf("handle"), closed)
    }

    @Test
    fun cancelledProviderFailureDoesNotFallBack() {
        val calls = mutableListOf<String>()
        assertThrows(CancellationException::class.java) {
            runBlocking {
                openReaderResource<String, String>("original", "copy", {}) {
                    calls.add(it)
                    currentCoroutineContext().cancel()
                    throw IOException()
                }
            }
        }
        assertEquals(listOf("copy"), calls)
    }

    @Test
    fun exactSpaceBudgetAcceptsMultipleChunks() = runBlocking {
        val bytes = ByteArray(DEFAULT_BUFFER_SIZE + 1) { it.toByte() }
        val output = ByteArrayOutputStream()
        copyPdfBytes(bytes.inputStream(), output, bytes.size.toLong())
        assertArrayEquals(bytes, output.toByteArray())
    }

    @Test
    fun oversizedStreamNeverWritesBeyondBudget() {
        val bytes = ByteArray(DEFAULT_BUFFER_SIZE + 1)
        val output = ByteArrayOutputStream()
        assertThrows(IOException::class.java) {
            runBlocking { copyPdfBytes(bytes.inputStream(), output, DEFAULT_BUFFER_SIZE.toLong()) }
        }
        assertEquals(DEFAULT_BUFFER_SIZE, output.size())
    }

    @Test(timeout = 5_000)
    fun stalledProviderStopsInsteadOfLooping() {
        val input = object : InputStream() {
            override fun read(): Int = -1
            override fun read(bytes: ByteArray, offset: Int, length: Int): Int = 0
        }
        assertThrows(IOException::class.java) {
            runBlocking { copyPdfBytes(input, ByteArrayOutputStream(), 1L) }
        }
    }

    @Test
    fun offlineHeaderCheckAcceptsPreambleAndRejectsNonPdfFiles() {
        val file = File.createTempFile("offline", ".pdf")
        try {
            assertFalse(hasPdfHeader(file))
            file.writeText("incomplete")
            assertFalse(hasPdfHeader(file))
            file.writeText("  %PDF-1.7")
            assertTrue(hasPdfHeader(file))
        } finally {
            file.delete()
        }
    }
}
