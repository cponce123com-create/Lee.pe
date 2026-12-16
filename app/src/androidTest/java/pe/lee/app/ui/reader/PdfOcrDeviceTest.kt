package pe.lee.app.ui.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfOcrDeviceTest {
    @Test
    fun readsLatinWordsFromImageOnlyPage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("ocr-test", ".pdf", context.cacheDir)
        val image = Bitmap.createBitmap(900, 420, Bitmap.Config.ARGB_8888)
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 72f
            }
            image.eraseColor(Color.WHITE)
            Canvas(image).drawText("Lectura local", 80f, 220f, paint)
            val document = PdfDocument()
            try {
                val page = document.startPage(PdfDocument.PageInfo.Builder(image.width, image.height, 1).create())
                page.canvas.drawBitmap(image, 0f, 0f, null)
                document.finishPage(page)
                file.outputStream().use { document.writeTo(it) }
            } finally {
                document.close()
            }
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            PdfRenderer(descriptor).use { renderer ->
                val text = runBlocking { readScannedPage(renderer, Mutex(), 0, pdfPixelBudget(context)) }
                assertTrue(text.contains("Lectura", ignoreCase = true))
                assertTrue(text.contains("local", ignoreCase = true))
            }
        } finally {
            image.recycle()
            file.delete()
        }
    }
}
