package pe.lee.feature.audiobook

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.coverFitting
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import pe.lee.core.domain.audiobook.BookChapter
import pe.lee.core.domain.audiobook.BookChapters
import pe.lee.core.domain.audiobook.BookDocument
import pe.lee.core.domain.audiobook.XhtmlText

internal class BookText(val author: String?, val chapters: List<BookChapter>, val cover: ByteArray?)

/** Extracts the words of a book. Everything happens on the phone. */
internal object BookTextReader {
    const val COVER_SIZE = 600
    private const val COVER_QUALITY = 85

    suspend fun read(context: Context, uri: Uri, pdf: Boolean, onProgress: (Float) -> Unit): BookText = withContext(Dispatchers.IO) {
        val untitled = { number: Int -> context.getString(R.string.audiobook_untitled_chapter, number) }
        val book = if (pdf) PdfPages.read(context, uri, untitled, onProgress) else readEpub(context, uri, untitled, onProgress)
        if (book.chapters.none { it.characters > 0 }) throw IOException("The book has no readable text")
        book
    }

    private suspend fun readEpub(context: Context, uri: Uri, untitled: (Int) -> String, onProgress: (Float) -> Unit): BookText {
        val publication = openEpub(context, uri)
        try {
            val titles = mutableMapOf<String, String>()
            collectTitles(publication.tableOfContents, titles)
            val documents = publication.readingOrder.mapIndexed { index, link ->
                coroutineContext.ensureActive()
                onProgress(index / publication.readingOrder.size.toFloat())
                BookDocument(titles[file(link)], XhtmlText.paragraphs(content(publication, link)))
            }
            val author = publication.metadata.authors.firstOrNull()?.localizedName?.string?.takeIf { it.isNotBlank() }
            val cover = publication.coverFitting(Size(COVER_SIZE, COVER_SIZE * 2))?.let(::jpeg)
            return BookText(author, BookChapters.from(documents, untitled), cover)
        } finally {
            publication.close()
        }
    }

    /** A damaged page is skipped instead of losing the whole book. */
    private suspend fun content(publication: Publication, link: Link): String {
        val resource = publication.get(link) ?: return ""
        try {
            return resource.read().getOrElse { ByteArray(0) }.decodeToString()
        } finally {
            resource.close()
        }
    }

    private suspend fun openEpub(context: Context, uri: Uri): Publication {
        val url = uri.toAbsoluteUrl() ?: fail("Unsupported address")
        val http = DefaultHttpClient()
        val retriever = AssetRetriever(context.contentResolver, http)
        val asset = retriever.retrieve(url).getOrElse { fail("The file is not available") }
        val parser = DefaultPublicationParser(context = context, httpClient = http, assetRetriever = retriever, pdfFactory = null)
        return PublicationOpener(parser).open(asset, allowUserInteraction = false).getOrElse {
            asset.close()
            fail("The file is not a valid EPUB")
        }
    }

    private fun fail(message: String): Nothing = throw IOException(message)

    private fun collectTitles(links: List<Link>, titles: MutableMap<String, String>) {
        val pending = ArrayDeque(links)
        while (pending.isNotEmpty()) {
            val link = pending.removeFirst()
            link.title?.trim()?.takeIf { it.isNotEmpty() }?.let { title -> titles.getOrPut(file(link)) { title } }
            pending.addAll(0, link.children)
        }
    }

    private fun file(link: Link) = link.href.toString().substringBefore('#')

    fun jpeg(bitmap: Bitmap): ByteArray = ByteArrayOutputStream().also {
        bitmap.compress(Bitmap.CompressFormat.JPEG, COVER_QUALITY, it)
        bitmap.recycle()
    }.toByteArray()
}
