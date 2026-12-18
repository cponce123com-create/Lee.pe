package pe.lee.app.ui.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

/**
 * Renders only the first page of VISIBLE local PDF books, on Dispatchers.IO.
 * The tiny bitmap is cached in RAM; no server, external image library, network
 * permission or full-document rendering is required.
 */
internal sealed interface PdfCoverCacheLookup<out T> {
    data object Miss : PdfCoverCacheLookup<Nothing>
    data object Failed : PdfCoverCacheLookup<Nothing>
    data class Hit<T>(val value: T) : PdfCoverCacheLookup<T>
}

internal suspend fun <T : Any> loadPdfCoverAfterCacheCheck(
    permits: Semaphore,
    lookup: () -> PdfCoverCacheLookup<T>,
    render: suspend () -> T?,
): T? = when (val first = lookup()) {
    is PdfCoverCacheLookup.Hit -> first.value
    PdfCoverCacheLookup.Failed -> null
    PdfCoverCacheLookup.Miss -> permits.withPermit {
        when (val second = lookup()) {
            is PdfCoverCacheLookup.Hit -> second.value
            PdfCoverCacheLookup.Failed -> null
            PdfCoverCacheLookup.Miss -> render()
        }
    }
}

fun releaseLibraryCovers() {
    PdfThumbnailCache.releaseImages()
    releaseEpubImages()
}

private object PdfThumbnailCache {
    private const val MAX_WIDTH = 160
    private const val MAX_HEIGHT = 220
    private const val MAX_CACHE_KIB = 6 * 1024

    private val thumbnails = object : LruCache<String, Bitmap>(MAX_CACHE_KIB) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.allocationByteCount - 1) / 1024 + 1
    }
    private val failed = object : LruCache<String, Boolean>(256) {}

    /**
     * A fling composes and discards dozens of cards; opening a PdfRenderer for
     * each one spiked file descriptors and native memory. Two renders at a time
     * keep the grid responsive without the stampede (P-04).
     */
    private val permits = Semaphore(2)
    private val gate = CoverLoadGate()

    fun releaseImages() = thumbnails.evictAll()

    suspend fun load(context: Context, uri: Uri): Bitmap? {
        coroutineContext.ensureActive()
        val key = uri.toString()
        return gate.withKey(key) { loadCached(context, uri, key) }
    }

    private fun renderFirstPage(context: Context, uri: Uri): Bitmap? {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
        return descriptor.use { fd ->
            PdfRenderer(fd).use { renderer ->
                if (renderer.pageCount <= 0) null else renderer.openPage(0).use { page -> renderThumbnail(page) }
            }
        }
    }

    private fun renderThumbnail(page: PdfRenderer.Page): Bitmap? {
        if (page.width <= 0 || page.height <= 0) return null
        val ratio = min(MAX_WIDTH.toFloat() / page.width, MAX_HEIGHT.toFloat() / page.height)
        val width = (page.width * ratio).roundToInt().coerceIn(1, MAX_WIDTH)
        val height = (page.height * ratio).roundToInt().coerceIn(1, MAX_HEIGHT)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            Canvas(bitmap).drawColor(AndroidColor.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }

    private suspend fun loadCached(context: Context, uri: Uri, key: String): Bitmap? = loadPdfCoverAfterCacheCheck(
        permits = permits,
        lookup = {
            synchronized(thumbnails) {
                thumbnails.get(key)?.let { PdfCoverCacheLookup.Hit(it) }
                    ?: if (failed.get(key) == true) PdfCoverCacheLookup.Failed else PdfCoverCacheLookup.Miss
            }
        },
    ) {
        coroutineContext.ensureActive()
        var cacheFailure = true
        val result = try {
            renderFirstPage(context, uri)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: SecurityException) {
            cacheFailure = false
            null
        } catch (_: Exception) {
            null
        }
        synchronized(thumbnails) {
            if (result == null) {
                if (cacheFailure) failed.put(key, true)
            } else {
                thumbnails.put(key, result)
            }
        }
        result
    }
}

/**
 * A missing, password-protected, remote-only or invalid PDF falls back to a
 * built-in icon. Never show the thumbnail as if it came from a third-party API.
 */
@Composable
internal fun LocalPdfCover(originalUri: Uri, offlineCopyUri: Uri?, modifier: Modifier = Modifier, ready: (Bitmap?) -> Unit = {}) {
    val sourceUri = offlineCopyUri ?: originalUri
    val context = androidx.compose.ui.platform.LocalContext.current
    val bitmap by key(sourceUri) {
        produceState<Bitmap?>(initialValue = null, key1 = sourceUri) {
            value = withContext(Dispatchers.IO) {
                coroutineContext.ensureActive()
                PdfThumbnailCache.load(context.applicationContext, sourceUri)
            }
        }
    }
    SideEffect { ready(bitmap) }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (bitmap == null) {
            Icon(
                imageVector = Icons.Default.PictureAsPdf,
                contentDescription = null,
                tint = Color.White,
            )
        } else {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = stringResource(R.string.library_pdf_thumbnail_description),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
