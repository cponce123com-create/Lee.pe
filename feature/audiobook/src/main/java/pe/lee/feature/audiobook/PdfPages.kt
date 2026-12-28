package pe.lee.feature.audiobook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import pe.lee.core.domain.audiobook.BookChapters
import pe.lee.core.domain.audiobook.PdfText

/** Recognizes the text of each page, so scanned books work like the others. */
internal object PdfPages {
    private const val PAGE_WIDTH = 1500
    private const val MAX_PAGE_HEIGHT = 2400

    suspend fun read(context: Context, uri: Uri, untitled: (Int) -> String, onProgress: (Float) -> Unit): BookText {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("The file is not available")
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        // PdfRenderer owns the descriptor only after it opens successfully.
        val renderer = runCatching { PdfRenderer(descriptor) }.getOrElse {
            descriptor.close()
            recognizer.close()
            throw IOException("The file is not a valid PDF", it)
        }
        try {
            val pages = List(renderer.pageCount) { index ->
                coroutineContext.ensureActive()
                onProgress(index / renderer.pageCount.toFloat())
                recognize(renderer, recognizer, index)
            }
            val cover = BookTextReader.jpeg(render(renderer, 0, BookTextReader.COVER_SIZE))
            return BookText(null, BookChapters.from(listOf(PdfText.document(pages)), untitled), cover)
        } finally {
            renderer.close()
            recognizer.close()
        }
    }

    private fun recognize(renderer: PdfRenderer, recognizer: TextRecognizer, index: Int): String {
        val bitmap = render(renderer, index, PAGE_WIDTH)
        try {
            return Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).text
        } finally {
            bitmap.recycle()
        }
    }

    private fun render(renderer: PdfRenderer, index: Int, width: Int): Bitmap = renderer.openPage(index).use { page ->
        val height = (width * page.height / page.width.coerceAtLeast(1)).coerceIn(1, MAX_PAGE_HEIGHT)
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }
}
