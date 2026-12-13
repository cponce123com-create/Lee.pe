package pe.lee.app.ui.reader

import android.content.res.Resources
import android.graphics.pdf.PdfRenderer
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pe.lee.app.R

internal data class PdfSearchOutcome(val results: List<PdfSearchResult>, val message: String)

private const val SEARCH_LIMIT = 100
private const val PREFIX_LENGTH = 45
private const val SUFFIX_LENGTH = 75

internal data class PdfPageMatches(val hasText: Boolean, val matches: List<PdfSearchResult>)

internal enum class PdfSearchStatus { EMPTY, NO_TEXT, NOT_FOUND, FOUND, LIMITED }

internal data class PdfMatches(val results: List<PdfSearchResult>, val status: PdfSearchStatus)

internal fun pdfSearchSnippet(text: String, index: Int, term: String): String {
    if (index !in text.indices) return term
    var start = (index - PREFIX_LENGTH).coerceAtLeast(0)
    var end = minOf(text.length.toLong(), index.toLong() + term.length + SUFFIX_LENGTH).toInt()
    if (start > 0 && text[start].isLowSurrogate()) start--
    if (end < text.length && text[end].isLowSurrogate()) end++
    return buildString {
        if (start > 0) append('…')
        append(text.substring(start, end).trim())
        if (end < text.length) append('…')
    }
}

internal fun pdfSearchBounds(left: Float, top: Float, right: Float, bottom: Float, width: Int, height: Int): PdfNormalizedRect? {
    if (width <= 0 || height <= 0) return null
    val rect = PdfNormalizedRect(
        left = (left / width).coerceIn(0f, 1f),
        top = (top / height).coerceIn(0f, 1f),
        right = (right / width).coerceIn(0f, 1f),
        bottom = (bottom / height).coerceIn(0f, 1f),
    )
    return rect.takeIf { it.left < it.right && it.top < it.bottom }
}

internal suspend fun collectPdfMatches(
    pageCount: Int,
    term: String,
    readPage: suspend (index: Int, remaining: Int) -> PdfPageMatches,
): PdfMatches {
    if (term.isBlank()) return PdfMatches(emptyList(), PdfSearchStatus.EMPTY)
    val matches = mutableListOf<PdfSearchResult>()
    var hasText = false
    for (index in 0 until pageCount) {
        coroutineContext.ensureActive()
        val remaining = SEARCH_LIMIT - matches.size
        val page = readPage(index, remaining)
        coroutineContext.ensureActive()
        hasText = hasText || page.hasText
        matches.addAll(page.matches.take(remaining))
        if (matches.size == SEARCH_LIMIT) break
    }
    val status = when {
        matches.size == SEARCH_LIMIT -> PdfSearchStatus.LIMITED
        matches.isNotEmpty() -> PdfSearchStatus.FOUND
        hasText -> PdfSearchStatus.NOT_FOUND
        else -> PdfSearchStatus.NO_TEXT
    }
    return PdfMatches(matches, status)
}

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun PdfRenderer.Page.findMatches(index: Int, term: String, remaining: Int): PdfPageMatches {
    val content = getTextContents()
    val hits = searchText(term)
    val text = if (hits.isEmpty()) "" else content.joinToString(separator = "") { it.text }
    val matches = hits.asSequence().take(remaining).map { match ->
        val rects = match.bounds.mapNotNull { bounds ->
            pdfSearchBounds(bounds.left, bounds.top, bounds.right, bounds.bottom, width, height)
        }
        PdfSearchResult(index, pdfSearchSnippet(text, match.textStartIndex, term), rects)
    }.toList()
    return PdfPageMatches(content.any { it.text.isNotBlank() }, matches)
}

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
internal suspend fun searchPdfDocument(
    renderer: PdfRenderer,
    pageCount: Int,
    term: String,
    renderMutex: Mutex,
    resources: Resources,
): PdfSearchOutcome {
    val outcome = collectPdfMatches(pageCount, term) { index, remaining ->
        renderMutex.withLock {
            withContext(Dispatchers.IO) {
                renderer.openPage(index).use { page -> page.findMatches(index, term, remaining) }
            }
        }
    }
    val count = outcome.results.size
    val message = when (outcome.status) {
        PdfSearchStatus.LIMITED -> resources.getString(R.string.pdf_search_limit_shown)
        PdfSearchStatus.FOUND -> resources.getQuantityString(R.plurals.pdf_search_matches_count, count, count)
        PdfSearchStatus.NO_TEXT -> resources.getString(R.string.pdf_search_no_selectable_text)
        PdfSearchStatus.EMPTY, PdfSearchStatus.NOT_FOUND -> resources.getString(R.string.pdf_search_no_matches)
    }
    return PdfSearchOutcome(outcome.results, message)
}
