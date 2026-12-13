package pe.lee.app.ui.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pe.lee.app.R
import pe.lee.core.domain.ReaderAnnotation

internal fun pdfPageLocator(pageIndex: Int): String = JSONObject().put("format", "pdf-page").put("pageIndex", pageIndex).toString()

internal data class PdfNormalizedRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

internal data class PdfSelectedText(val text: String, val rects: List<PdfNormalizedRect>)

internal data class PdfSearchResult(val pageIndex: Int, val text: String, val rects: List<PdfNormalizedRect>)

internal data class PdfHighlightOverlay(val rect: PdfNormalizedRect, val colorArgb: Int, val underline: Boolean = false)

internal fun pdfTextLocator(pageIndex: Int, rects: List<PdfNormalizedRect>): String = JSONObject().apply {
    put("format", "pdf-text")
    put("pageIndex", pageIndex)
    put(
        "rects",
        JSONArray().apply {
            rects.forEach { rect ->
                put(
                    JSONObject()
                        .put("left", rect.left)
                        .put("top", rect.top)
                        .put("right", rect.right)
                        .put("bottom", rect.bottom),
                )
            }
        },
    )
}.toString()

internal fun pdfHighlightOverlays(annotations: List<ReaderAnnotation>, pageIndex: Int): List<PdfHighlightOverlay> = annotations
    .filter { it.kind == "HIGHLIGHT" || it.kind == "UNDERLINE" }
    .flatMap { annotation ->
        runCatching {
            val json = JSONObject(annotation.locatorJson)
            if (json.optInt("pageIndex", -1) != pageIndex) return@runCatching emptyList()
            val storedRects = json.optJSONArray("rects") ?: return@runCatching emptyList()
            (0 until storedRects.length()).mapNotNull { index ->
                val rect = storedRects.optJSONObject(index) ?: return@mapNotNull null
                val bounds = PdfNormalizedRect(
                    left = rect.optDouble("left").toFloat().coerceIn(0f, 1f),
                    top = rect.optDouble("top").toFloat().coerceIn(0f, 1f),
                    right = rect.optDouble("right").toFloat().coerceIn(0f, 1f),
                    bottom = rect.optDouble("bottom").toFloat().coerceIn(0f, 1f),
                )
                if (!(bounds.left < bounds.right && bounds.top < bounds.bottom)) return@mapNotNull null
                PdfHighlightOverlay(
                    rect = bounds,
                    colorArgb = annotation.colorArgb ?: DEFAULT_PDF_HIGHLIGHT_COLOR,
                    underline = annotation.kind == "UNDERLINE",
                )
            }
        }.getOrDefault(emptyList())
    }

internal const val DEFAULT_PDF_HIGHLIGHT_COLOR = 0xFFFFD54F.toInt()
internal const val PDF_SEARCH_HIGHLIGHT_COLOR = 0xFF42A5F5.toInt()
internal const val MAX_PDF_BITMAP_PIXELS = 4_194_304L

/** Copies abandoned by a killed process are removed before the next open. */
private const val STALE_COPY_AGE_MS = 7L * 24L * 60L * 60L * 1000L

private fun purgeStaleCopies(context: Context) {
    val cutoff = System.currentTimeMillis() - STALE_COPY_AGE_MS
    context.cacheDir?.listFiles { file ->
        file.isFile &&
            file.name.startsWith("lee-pe-") &&
            file.name.endsWith(".pdf") &&
            file.lastModified() < cutoff
    }?.forEach { stale -> runCatching { stale.delete() } }
}

internal data class PdfBitmapSize(val width: Int, val height: Int)

internal fun pdfBitmapSize(
    pageWidth: Int,
    pageHeight: Int,
    maxWidthPx: Int,
    maxHeightPx: Int? = null,
    maxPixels: Long = MAX_PDF_BITMAP_PIXELS,
): PdfBitmapSize {
    require(pageWidth > 0 && pageHeight > 0)
    val sourcePixels = pageWidth.toLong() * pageHeight.toLong()
    val budget = maxPixels.coerceAtLeast(1L)
    val memoryScale = sqrt(budget.toDouble() / sourcePixels).toFloat()
    val widthScale = maxWidthPx.coerceAtLeast(1).toFloat() / pageWidth
    val heightScale = maxHeightPx?.let { it.coerceAtLeast(1).toFloat() / pageHeight }
        ?: Float.POSITIVE_INFINITY
    val scale = minOf(widthScale, heightScale, 2f, memoryScale)

    var width = (pageWidth * scale).roundToInt().coerceAtLeast(1)
    var height = (pageHeight * scale).roundToInt().coerceAtLeast(1)
    // Extreme aspect ratios can round the short side up to one pixel.
    // Cap the long side directly instead of decrementing millions of times.
    if (width.toLong() * height > budget) {
        if (width >= height) {
            width = (budget / height).toInt()
        } else {
            height = (budget / width).toInt()
        }
    }
    return PdfBitmapSize(width, height)
}

/**
 * A page bitmap costs four bytes per pixel. On a low-RAM device the previous
 * fixed budget (4 Mpx = 16 MB) could hold several pages at once and end in an
 * OutOfMemoryError while scrolling (P-05).
 */
internal fun pdfPixelBudget(context: Context): Long =
    if (context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true) {
        LOW_RAM_PDF_BITMAP_PIXELS
    } else {
        MAX_PDF_BITMAP_PIXELS
    }

internal const val LOW_RAM_PDF_BITMAP_PIXELS = 2_097_152L

internal class PdfHandle(val renderer: PdfRenderer, val cachedCopy: File?) : AutoCloseable {
    override fun close() {
        try {
            renderer.close()
        } finally {
            cachedCopy?.delete()
        }
    }
}

@Composable
internal fun PdfContinuousPage(
    renderer: PdfRenderer?,
    renderMutex: Mutex,
    pageIndex: Int,
    targetWidthPx: Int,
    highlights: List<PdfHighlightOverlay>,
) {
    var bitmap by remember(renderer, pageIndex, targetWidthPx) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(renderer, pageIndex, targetWidthPx) { mutableStateOf(false) }
    val appContext = LocalContext.current.applicationContext
    val pixelBudget = remember(appContext) { pdfPixelBudget(appContext) }

    LaunchedEffect(renderer, pageIndex, targetWidthPx, pixelBudget) {
        val currentRenderer = renderer ?: return@LaunchedEffect
        renderFailed = false
        try {
            bitmap = renderMutex.withLock {
                withContext(Dispatchers.IO) {
                    val page = currentRenderer.openPage(pageIndex)
                    try {
                        val size = pdfBitmapSize(
                            page.width,
                            page.height,
                            maxWidthPx = targetWidthPx,
                            maxHeightPx = 2200,
                            maxPixels = pixelBudget,
                        )
                        Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(android.graphics.Color.WHITE)
                            page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    } finally {
                        page.close()
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            renderFailed = true
        }
    }

    // No manual recycle(): the page bitmap is replaced while Compose may still be
    // drawing the previous frame, and recycling it there crashes the render thread.
    bitmap?.let { pageBitmap ->
        Box(modifier = Modifier.fillMaxWidth().clipToBounds()) {
            Image(
                bitmap = pageBitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.pdf_page_number, pageIndex + 1),
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth,
            )
            if (highlights.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    highlights.forEach { highlight ->
                        val rect = highlight.rect
                        if (highlight.underline) {
                            val y = rect.bottom * size.height - 1.dp.toPx()
                            drawLine(
                                color = Color(highlight.colorArgb),
                                start = Offset(rect.left * size.width, y),
                                end = Offset(rect.right * size.width, y),
                                strokeWidth = 2.dp.toPx(),
                            )
                        } else {
                            drawRect(
                                color = Color(highlight.colorArgb).copy(alpha = 0.40f),
                                topLeft = Offset(rect.left * size.width, rect.top * size.height),
                                size = Size(
                                    (rect.right - rect.left) * size.width,
                                    (rect.bottom - rect.top) * size.height,
                                ),
                            )
                        }
                    }
                }
            }
        }
    } ?: Box(
        modifier = Modifier.fillMaxWidth().height(220.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (renderFailed) {
            Text(stringResource(R.string.pdf_render_page_failed, pageIndex + 1), color = Color.White)
        } else {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
        }
    }
}

internal suspend fun openReaderPdf(context: Context, uri: Uri, offline: Uri?): PdfHandle =
    openReaderResource(uri, offline, PdfHandle::close) { source -> openPdf(context, source) }

private suspend fun openPdf(context: Context, uri: Uri): PdfHandle {
    purgeStaleCopies(context)
    val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
        ?: throw IOException(context.getString(R.string.pdf_open_provider_failed))
    val sourceSizeBytes = runCatching { descriptor.statSize }.getOrDefault(-1L)
    return try {
        PdfHandle(openRenderer(descriptor), null)
    } catch (_: IllegalArgumentException) {
        // A non-seekable provider needs a private, seekable file.
        openSeekableCopy(context, uri, sourceSizeBytes)
    }
}

private fun openRenderer(descriptor: ParcelFileDescriptor): PdfRenderer {
    var transferred = false
    return try {
        PdfRenderer(descriptor).also { transferred = true }
    } finally {
        if (!transferred) runCatching { descriptor.close() }
    }
}

private suspend fun openSeekableCopy(context: Context, uri: Uri, sourceSizeBytes: Long): PdfHandle {
    val copy = File.createTempFile("lee-pe-", ".pdf", context.cacheDir)
    var transferred = false
    return try {
        val availableBytes = StatFs(context.cacheDir.path).availableBytes
        if (sourceSizeBytes > 0L && sourceSizeBytes > availableBytes) {
            throw IOException(context.getString(R.string.pdf_open_no_space))
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            copy.outputStream().use { output ->
                copyPdfBytes(input, output, availableBytes)
            }
        } ?: throw IOException(context.getString(R.string.pdf_open_read_failed))
        coroutineContext.ensureActive()
        val descriptor = ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY)
        PdfHandle(openRenderer(descriptor), copy).also { transferred = true }
    } finally {
        if (!transferred) copy.delete()
    }
}

internal suspend fun copyPdfBytes(input: InputStream, output: OutputStream, availableBytes: Long) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var remaining = availableBytes
    while (true) {
        coroutineContext.ensureActive()
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) throw IOException("PDF provider made no progress")
        if (count > remaining) throw IOException("Insufficient space for the temporary PDF")
        output.write(buffer, 0, count)
        remaining -= count
    }
}
