package pe.lee.app.ui.reader

import android.graphics.pdf.PdfRenderer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pe.lee.app.R
import pe.lee.core.domain.LocalTextLimits

private const val OCR_WIDTH = 1700
private const val OCR_HEIGHT = 2400

internal suspend fun readScannedPage(renderer: PdfRenderer, mutex: Mutex, index: Int, budget: Long): String = withContext(Dispatchers.IO) {
    val bitmap = mutex.withLock {
        renderer.openPage(index).use { page ->
            renderPdfBitmap(page, OCR_WIDTH, budget, OCR_HEIGHT)
        }
    }
    try {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).text.trim()
        } finally {
            recognizer.close()
        }
    } finally {
        bitmap.recycle()
    }
}

internal fun ocrExcerpt(text: String): String {
    val prefix = text.take(LocalTextLimits.ANNOTATION_TEXT)
    return if (prefix.lastOrNull()?.isHighSurrogate() == true) prefix.dropLast(1) else prefix
}

@Composable
internal fun PdfOcrAction(page: Int, read: suspend (Int) -> String, onText: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var excerpt by remember { mutableStateOf<String?>(null) }
    TextButton(
        enabled = !running,
        onClick = {
            running = true
            message = null
            excerpt = null
            scope.launch {
                try {
                    val result = read(page)
                    when {
                        result.isBlank() -> message = R.string.pdf_ocr_empty
                        result.length > LocalTextLimits.ANNOTATION_TEXT -> excerpt = ocrExcerpt(result)
                        else -> onText(result)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message = R.string.pdf_ocr_failed
                } finally {
                    running = false
                }
            }
        },
    ) {
        Text(stringResource(if (running) R.string.pdf_ocr_running else R.string.pdf_ocr_start, page + 1))
    }
    message?.let { Text(stringResource(it)) }
    excerpt?.let { text ->
        TextButton(onClick = { onText(text) }) { Text(stringResource(R.string.pdf_ocr_partial, text.length)) }
    }
}
