package pe.lee.app.ui.library

import pe.lee.core.domain.library.SearchBooksUseCase

private const val FINAL_STRETCH = 0.8f
private const val RECENT_LIMIT = 8

/** Stable top eight. Equal timestamps keep catalog order without sorting every book. */
internal fun <T> recentItems(items: List<T>, timestamp: (T) -> Long?): List<T> {
    val recent = ArrayList<Pair<Long, T>>(RECENT_LIMIT)
    for (item in items) {
        val time = timestamp(item) ?: continue
        val position = recent.indexOfFirst { it.first < time }.let { if (it < 0) recent.size else it }
        if (position < RECENT_LIMIT) {
            if (recent.size == RECENT_LIMIT) recent.removeAt(recent.lastIndex)
            recent.add(position, time to item)
        }
    }
    return recent.map { it.second }
}

internal class CatalogIndex(val books: List<LocalBook>) {
    val search = librarySearchIndex(books)
    val recent = recentItems(books) { book ->
        if (book.format != "Audio" && book.readProgress > 0f && book.readProgress < 1f) book.lastOpenedAt ?: 0L else null
    }
}

/**
 * Catalog filtered, sorted and ranked once, away from the UI thread.
 *
 * With 10 000 books the index + filter + sort measured ~1 s of CPU on a JVM
 * (see docs/METRICAS.md); doing it inside composition blocked the main thread on
 * every Room emission (P-06).
 */
internal data class CatalogResult(val visible: List<LocalBook>, val ordered: List<LocalBook>, val continueReading: List<LocalBook>)

internal fun computeCatalog(
    books: List<LocalBook>,
    query: String,
    filter: LibraryFilter,
    collection: String?,
    sortMode: LibrarySortMode,
    titleComparator: Comparator<String>,
    index: CatalogIndex = CatalogIndex(books),
): CatalogResult {
    val visible = index.search.matching(query) { book ->
        matchesCatalogFilter(
            format = book.format,
            readProgress = book.readProgress,
            isFavorite = book.isFavorite,
            hasOfflineCopy = book.offlineCopyUri != null,
            collectionNames = book.collectionNames,
            selectedCollection = collection,
            filter = filter,
        )
    }
    val ordered = when (sortMode) {
        LibrarySortMode.CUSTOM -> visible
        LibrarySortMode.LAST_READ -> visible.sortedByDescending { it.lastOpenedAt ?: 0L }
        LibrarySortMode.IMPORT_DATE -> visible.sortedByDescending { it.importedAt }
        LibrarySortMode.PROGRESS -> visible.sortedByDescending { it.readProgress }
        LibrarySortMode.TITLE_DESC ->
            visible.sortedWith(compareByDescending(titleComparator) { it.title })
        LibrarySortMode.TITLE_ASC ->
            visible.sortedWith(compareBy(titleComparator) { it.title })
    }
    return CatalogResult(visible = visible, ordered = ordered, continueReading = index.recent)
}

/**
 * Pure filter decision, kept free of Android types so it can be unit tested.
 */
internal fun matchesCatalogFilter(
    format: String,
    readProgress: Float,
    isFavorite: Boolean,
    hasOfflineCopy: Boolean,
    collectionNames: List<String>,
    selectedCollection: String?,
    filter: LibraryFilter,
): Boolean {
    if (selectedCollection != null && selectedCollection !in collectionNames) return false
    return when (filter) {
        LibraryFilter.TO_READ -> format != "Audio" && readProgress <= 0f
        LibraryFilter.OFFLINE_COPY -> hasOfflineCopy
        LibraryFilter.UNASSIGNED -> collectionNames.isEmpty()
        LibraryFilter.IN_PROGRESS -> format != "Audio" && readProgress > 0f && readProgress < 1f
        LibraryFilter.COMPLETED -> format != "Audio" && readProgress >= 1f
        LibraryFilter.ALMOST_DONE -> format != "Audio" && readProgress >= FINAL_STRETCH && readProgress < 1f
        LibraryFilter.FAVORITES -> isFavorite
        LibraryFilter.EPUB -> format == "EPUB"
        LibraryFilter.PDF -> format == "PDF"
        LibraryFilter.AUDIO -> format == "Audio"
        LibraryFilter.ALL -> true
    }
}

/** Rebuilt only when the catalog changes, rather than normalizing all books on every keystroke. */
internal fun librarySearchIndex(books: List<LocalBook>) = SearchBooksUseCase(books) { book ->
    "${book.title} ${book.format} ${book.collectionNames.joinToString(" ")}"
}

/** Only sort visible placements. Preserve the catalog order of books absent from the shelf. */
internal fun <T> BookshelfLayout.orderVisible(visible: List<T>, id: (T) -> String): List<T> {
    val remaining = visible.associateByTo(LinkedHashMap(), id)
    val placements = books.filter { it.bookId in remaining }.sortedWith(compareBy({ it.shelf }, { it.order }))
    return buildList(visible.size) {
        placements.forEach { placement -> remaining.remove(placement.bookId)?.let { add(it) } }
        addAll(remaining.values)
    }
}
