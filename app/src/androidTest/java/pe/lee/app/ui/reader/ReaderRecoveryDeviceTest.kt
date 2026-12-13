package pe.lee.app.ui.reader

import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderRecoveryDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun pdfUsesOriginalWhenOfflineCopyIsCorrupt() {
        val original = File.createTempFile("original", ".pdf", context.cacheDir)
        val copy = File.createTempFile("offline", ".pdf", context.cacheDir)
        try {
            val document = PdfDocument()
            try {
                val page = document.startPage(PdfDocument.PageInfo.Builder(320, 180, 1).create())
                document.finishPage(page)
                original.outputStream().use(document::writeTo)
            } finally {
                document.close()
            }
            copy.writeText("incomplete")
            val handle = runBlocking { openReaderPdf(context, Uri.fromFile(original), Uri.fromFile(copy)) }
            handle.use {
                assertEquals(1, it.renderer.pageCount)
                it.renderer.openPage(0).use { page -> assertEquals(320, page.width) }
            }
            assertEquals("incomplete", copy.readText())
        } finally {
            original.delete()
            copy.delete()
        }
    }

    @Test
    fun epubReopensBundledBookAfterOfflineFileDisappears() {
        val original = File.createTempFile("original", ".epub", context.cacheDir)
        try {
            context.assets.open("el-tesoro-de-los-incas.epub").use { input ->
                original.outputStream().use { output -> input.copyTo(output) }
            }
            val missing = Uri.fromFile(File(original.parentFile, original.name + ".missing.epub"))
            val publication = runBlocking { openReaderEpub(context, Uri.fromFile(original), missing) }
            try {
                assertTrue(publication.readingOrder.isNotEmpty())
            } finally {
                publication.close()
            }
        } finally {
            original.delete()
        }
    }
}
