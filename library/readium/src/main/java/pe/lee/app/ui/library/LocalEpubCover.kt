package pe.lee.app.ui.library

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.services.coverFitting
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

/**
 * Extracts actual EPUB cover metadata through the project's existing Readium engine.
 * Does not download cover art or rely on a cover API. Only visible cards trigger work.
 */
internal sealed interface EpubCoverCacheLookup<out T> {
    data object Miss : EpubCoverCacheLookup<Nothing>
    data object Failed : EpubCoverCacheLookup<Nothing>
    data class Hit<T>(val value: T) : EpubCoverCacheLookup<T>
}

internal suspend fun <T : Any> loadEpubCoverAfterCacheCheck(
    permits: Semaphore,
    lookup: () -> EpubCoverCacheLookup<T>,
    extract: suspend () -> T?,
): T? = when (val first = lookup()) {
    is EpubCoverCacheLookup.Hit -> first.value
    EpubCoverCacheLookup.Failed -> null
    EpubCoverCacheLookup.Miss -> permits.withPermit {
        when (val second = lookup()) {
            is EpubCoverCacheLookup.Hit -> second.value
            EpubCoverCacheLookup.Failed -> null
            EpubCoverCacheLookup.Miss -> extract()
        }
    }
}

fun releaseEpubImages() = EpubCoverCache.releaseImages()

internal object EpubCoverCache {
    /**
     * At most two EPUB parses at a time: enough to fill a visible grid row
     * without opening dozens of archives while the user scrolls (P-03). A global
     * mutex serialized every cover behind the first one.
     */
    private val permits = Semaphore(2)
    private val gate = CoverLoadGate()
    private val details = LruCache<String, EpubBookDetails>(512)
    private val images = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.allocationByteCount - 1) / 1024 + 1
    }
    private val failures = object : LruCache<String, Boolean>(256) {}

    fun releaseImages() = images.evictAll()

    suspend fun get(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val key = uri.toString()
        gate.withKey(key) { loadCached(context, uri, key) }
    }

    suspend fun details(context: Context, uri: Uri): EpubBookDetails? {
        val key = uri.toString()
        details.get(key)?.let { return it }
        get(context, uri)
        return details.get(key)
    }

    private suspend fun loadCached(context: Context, uri: Uri, key: String): Bitmap? {
        return loadEpubCoverAfterCacheCheck(
            permits = permits,
            lookup = {
                synchronized(images) {
                    images.get(key)?.let { EpubCoverCacheLookup.Hit(it) }
                        ?: if (failures.get(key) == true) EpubCoverCacheLookup.Failed else EpubCoverCacheLookup.Miss
                }
            },
        ) {
            coroutineContext.ensureActive()
            var cacheFailure = true
            val bitmap = try {
                val assetUrl = uri.toAbsoluteUrl() ?: return@loadEpubCoverAfterCacheCheck null
                val httpClient = DefaultHttpClient()
                val retriever = AssetRetriever(context.contentResolver, httpClient)
                val asset = retriever.retrieve(assetUrl).getOrElse {
                    failures.put(key, true)
                    return@loadEpubCoverAfterCacheCheck null
                }
                val parser = DefaultPublicationParser(
                    context = context,
                    httpClient = httpClient,
                    assetRetriever = retriever,
                    pdfFactory = null,
                )
                val publication = PublicationOpener(parser)
                    .open(asset, allowUserInteraction = false).getOrElse {
                        asset.close()
                        failures.put(key, true)
                        return@loadEpubCoverAfterCacheCheck null
                    }
                try {
                    details.put(key, epubBookDetails(publication.metadata))
                    publication.coverFitting(Size(360, 540))
                } finally {
                    publication.close()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                cacheFailure = false
                null
            } catch (_: Exception) {
                null
            }
            synchronized(images) {
                if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                    images.put(key, bitmap)
                } else if (cacheFailure) {
                    failures.put(key, true)
                }
            }
            bitmap
        }
    }
}

@Composable
fun LocalEpubCover(originalUri: Uri, offlineCopyUri: Uri?, modifier: Modifier = Modifier, ready: (Bitmap?) -> Unit = {}) {
    val sourceUri = offlineCopyUri ?: originalUri
    val context = androidx.compose.ui.platform.LocalContext.current
    val cover by key(sourceUri) {
        produceState<Bitmap?>(
            initialValue = null,
            key1 = sourceUri,
        ) {
            value = EpubCoverCache.get(context.applicationContext, sourceUri)
        }
    }
    SideEffect { ready(cover) }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (cover == null) {
            Icon(
                Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = Color.White,
            )
        } else {
            Image(
                bitmap = cover!!.asImageBitmap(),
                contentDescription = null, // parent's title describes the book
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
