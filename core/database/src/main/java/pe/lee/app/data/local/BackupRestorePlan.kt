package pe.lee.app.data.local

/** Only identity matters here. A local reading update after preview must not invalidate the match. */
data class BackupTarget(val bookId: String, val uri: String)

class BackupTargetsChangedException : IllegalStateException("Library matches changed since backup preview")

fun Map<String, BookEntity>.backupTargets(): Map<String, BackupTarget> = mapValues { (_, book) -> BackupTarget(book.id, book.uri) }

/** One write per local book and day. Repeated records never add time or reduce an existing duration. */
fun planSessionRestores(
    saved: List<ReadingSessionEntity>,
    mapped: Map<String, String>,
    current: List<ReadingSessionEntity>,
): Collection<ReadingSessionEntity> {
    val existing = current.associateBy { it.dayKey to it.bookUri }
    val updates = mutableMapOf<Pair<String, String>, ReadingSessionEntity>()
    for (session in saved) {
        val uri = mapped[session.bookUri] ?: continue
        val key = session.dayKey to uri
        val previous = updates[key] ?: existing[key]
        if (previous == null || previous.durationSeconds < session.durationSeconds) {
            updates[key] = session.copy(bookUri = uri)
        }
    }
    return updates.values
}

/** A sanitized or legacy archive can retain the progress percentage but lose the EPUB locator. */
fun shouldRestorePosition(saved: BookEntity, local: BookEntity): Boolean {
    val losesLocator = local.format.equals("EPUB", ignoreCase = true) &&
        !local.epubLocator.isNullOrBlank() &&
        saved.epubLocator.isNullOrBlank()
    val newer = (saved.lastOpenedAt ?: -1L) > (local.lastOpenedAt ?: -1L)
    val unopened = local.lastOpenedAt == null && local.readProgress == 0f && saved.readProgress > 0f
    return !losesLocator && (newer || unopened)
}
