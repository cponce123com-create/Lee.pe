package pe.lee.app.ui.library

import pe.lee.core.domain.ReaderAnnotation
import pe.lee.feature.library.R

internal enum class NotebookFilter(val label: Int) {
    ALL(R.string.library_filter_all),
    NOTES(R.string.notebook_notes),
    CITATIONS(R.string.notebook_quotes),
    UNDERLINES(R.string.notebook_underlines),
    VOCABULARY(R.string.notebook_words),
    MARKS(R.string.notebook_marks),
    ;

    fun includes(entry: ReaderAnnotation): Boolean = when (this) {
        ALL -> true
        NOTES -> !entry.noteText.isNullOrBlank()
        CITATIONS -> !entry.selectedText.isNullOrBlank()
        UNDERLINES -> entry.kind == "UNDERLINE"
        VOCABULARY -> entry.noteText?.startsWith("#vocabulario\n") == true
        MARKS -> entry.kind == "BOOKMARK"
    }
}

internal fun notebookText(title: String, format: String, entry: ReaderAnnotation): String =
    normalizedLibraryText("$title $format ${entry.selectedText.orEmpty()} ${entry.noteText.orEmpty()}")

/** Search only user-visible fields. Split the query once, independently of the number of notes. */
internal fun <T> findPassages(
    entries: List<T>,
    query: String,
    filter: NotebookFilter,
    annotation: (T) -> ReaderAnnotation,
    text: (T) -> String,
): List<T> {
    val terms = normalizedLibraryText(query).split(' ').filter(String::isNotBlank).distinct()
    if (terms.isEmpty() && filter == NotebookFilter.ALL) return entries
    return entries.filter { passage ->
        filter.includes(annotation(passage)) && terms.all { term -> text(passage).contains(term) }
    }
}

/** Keep the daily suggestion stable when an existing note is edited. */
internal fun <T> dailyPassage(entries: List<T>, day: Long, annotation: (T) -> ReaderAnnotation): T? {
    val quotes = entries.filter { !annotation(it).selectedText.isNullOrBlank() }.sortedBy { annotation(it).id }
    if (quotes.isEmpty()) return null
    return quotes[Math.floorMod(day, quotes.size.toLong()).toInt()]
}

internal fun passageText(title: String, entry: ReaderAnnotation): String? {
    val quote = entry.selectedText?.trim()?.takeIf { it.isNotEmpty() }?.let { "«$it»" }
    val note = entry.noteText?.trim()?.takeIf { it.isNotEmpty() }
    if (quote == null && note == null) return null
    return listOfNotNull(title, quote, note).joinToString("\n\n")
}
