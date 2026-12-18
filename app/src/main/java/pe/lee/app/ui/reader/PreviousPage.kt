package pe.lee.app.ui.reader

/** One previous page per document, bounded by the reader's pixel budget. */
internal class PreviousPage<T> {
    private var entry: Pair<Int, T>? = null

    fun save(index: Int, value: T, bytes: Long, pixelBudget: Long) {
        val fits = bytes > 0 && bytes <= pixelBudget * Int.SIZE_BYTES / 2
        entry = if (index >= 0 && fits) index to value else null
    }

    fun take(index: Int): T? {
        val saved = entry
        clear()
        return saved?.takeIf { it.first == index }?.second
    }

    fun clear() {
        entry = null
    }
}
