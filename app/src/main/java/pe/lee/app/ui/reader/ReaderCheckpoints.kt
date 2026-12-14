package pe.lee.app.ui.reader

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pe.lee.core.domain.LocalTextLimits
import pe.lee.core.domain.ReaderBook

private const val SAVE_INTERVAL_MS = 2_000L

/** Called on the main thread. Persist the first location immediately and the latest one after a burst. */
internal class ReaderCheckpoints<T : Any>(private val scope: CoroutineScope, private val persist: (T) -> Unit) {
    private var timer: Job? = null
    private var pending: T? = null
    private var last: T? = null

    fun offer(position: T) {
        pending = position.takeUnless { it == last }
        if (timer == null && pending != null) {
            writePending()
            timer = scope.launch {
                do {
                    delay(SAVE_INTERVAL_MS)
                } while (writePending())
                timer = null
            }
        }
    }

    fun flush() {
        timer?.cancel()
        timer = null
        writePending()
    }

    private fun writePending(): Boolean {
        val position = pending ?: return false
        pending = null
        persist(position)
        last = position
        return true
    }
}

internal fun restoredPdfPage(book: ReaderBook?, legacyPage: Int, count: Int): Int {
    val saved = book?.takeIf {
        it.pdfPageIndex >= 0 && (it.lastOpenedAt != null || it.pdfPageIndex > 0 || it.readProgress > 0f)
    }?.pdfPageIndex ?: legacyPage
    return saved.coerceIn(0, count.coerceAtLeast(1) - 1)
}

internal fun pdfProgress(page: Int, count: Int): Float = if (count <= 1) 0f else page.coerceIn(0, count - 1).toFloat() / (count - 1)

/** A valid locator may include a fragment even when the spine only lists its document. */
internal fun <T : Any> resolveEpubLocator(
    primary: String?,
    fallback: String?,
    spine: List<String>,
    parse: (String) -> T?,
    href: (T) -> String,
): T? {
    if (spine.isEmpty()) return null
    val candidates = sequenceOf(primary, fallback).filterNotNull().distinct()
    return candidates.filter { it.length <= LocalTextLimits.LOCATOR_JSON && it.isNotBlank() }.firstNotNullOfOrNull { raw ->
        runCatching {
            val locator = parse(raw) ?: return@runCatching null
            val document = href(locator).substringBefore('#')
            locator.takeIf { document.isNotBlank() && spine.any { link -> link.substringBefore('#') == document } }
        }.getOrElse { failure ->
            if (failure is CancellationException || failure is Error) throw failure
            null
        }
    }
}
