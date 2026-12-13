package pe.lee.app.ui.reader

import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.system.ErrnoException
import android.system.OsConstants
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import pe.lee.app.R
import pe.lee.app.data.repository.SettingsRepository

class ReaderNavigationDeviceTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.filesDir, "bundled_books").apply { mkdirs() }

    private fun waitForError() {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("reader-retry").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    @Test
    fun pdfRetryRendersRestoredFileAndReturnsToCaller() {
        val file = File(directory, UUID.randomUUID().toString() + ".pdf")
        val uri = FileProvider.getUriForFile(context, context.packageName + ".bundled", file)
        val intent = Intent(context, PdfReaderActivity::class.java).setData(uri)
        try {
            ActivityScenario.launch<PdfReaderActivity>(intent).use { scenario ->
                waitForError()
                compose.onNodeWithContentDescription(context.getString(R.string.pdf_back)).assertDoesNotExist()
                writePdf(file)
                compose.onNodeWithTag("reader-retry").performScrollTo().performClick()
                val page = context.getString(R.string.pdf_page_rotation_content_description, 1, 0)
                compose.waitUntil(20_000) {
                    compose.onAllNodesWithContentDescription(page).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                compose.onNodeWithContentDescription(page).assertIsDisplayed()
                compose.onNodeWithTag("reader-retry").assertDoesNotExist()
                compose.onNodeWithContentDescription(context.getString(R.string.pdf_back)).performClick()
                compose.waitUntil(10_000) { scenario.state == Lifecycle.State.DESTROYED }
            }
        } finally {
            file.delete()
            SettingsRepository(context).removeBookScopedPreferences(uri.toString())
        }
    }

    @Test
    fun unavailableEpubAllowsReturningToCaller() {
        val file = File(directory, UUID.randomUUID().toString() + ".epub")
        val uri = FileProvider.getUriForFile(context, context.packageName + ".bundled", file)
        val intent = Intent(context, ReaderActivity::class.java).setData(uri)
        ActivityScenario.launch<ReaderActivity>(intent).use { scenario ->
            waitForError()
            compose.onNodeWithTag("reader-return").performScrollTo().performClick()
            compose.waitUntil(10_000) { scenario.state == Lifecycle.State.DESTROYED }
        }
    }

    @Test
    fun platformDiskFullErrorShowsStorageGuidance() {
        val failure = IOException(ErrnoException("write", OsConstants.ENOSPC))
        assertEquals(R.string.pdf_open_no_space, pdfOpenFailureMessage(failure))
    }

    private fun writePdf(file: File) {
        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(300, 400, 1).create())
            page.canvas.drawText("Lee.pe", 24f, 48f, Paint().apply { textSize = 20f })
            document.finishPage(page)
            file.outputStream().use(document::writeTo)
        } finally {
            document.close()
        }
    }
}
