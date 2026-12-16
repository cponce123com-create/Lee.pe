package pe.lee.app.ui.library

import java.security.MessageDigest
import pe.lee.app.data.local.LocalBackupSnapshot
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store

internal const val SYNC_PROGRESS = "peer-sync-reading-position"
private const val PEER = "note-peer"
private const val CURSOR = "note-peer-time"
private const val BINDINGS = "note-peer-bindings"
private const val SEEN = "note-peer-seen"
private const val MAX_SEEN = 100_000

internal fun LocalBackupPreview.syncBindings(): Map<String, String> {
    val books = archive.snapshot.books.associateBy { it.uri }
    return targets.mapValues { (uri, target) ->
        val book = books.getValue(uri)
        val fields = listOf(uri, book.title, book.format, target.bookId, target.uri)
        val data = fields.joinToString("") { "${it.length}:$it" }
        MessageDigest.getInstance("SHA-256").digest(data.toByteArray()).toHexString()
    }
}

internal data class NoteSubscription(val peer: String, val cursor: Long, val bindings: Set<String>, val seen: Set<String>) {
    fun approvedBooks(preview: LocalBackupPreview): Set<String> = preview.syncBindings().filterValues { it in bindings }.keys

    fun plan(preview: LocalBackupPreview): LocalBackupSnapshot {
        val current = preview.syncBindings()
        val incoming = preview.archive.snapshot
        return incoming.copy(
            annotations = incoming.annotations.filter { note ->
                note.id !in seen && current[note.bookUri]?.let(bindings::contains) == true
            },
        )
    }

    fun advance(created: Long, snapshot: LocalBackupSnapshot): NoteSubscription =
        rememberIds(snapshot.annotations.map { it.id }).copy(cursor = maxOf(cursor, created))

    fun rememberIds(ids: List<String>): NoteSubscription {
        val next = seen + ids
        check(next.size <= MAX_SEEN)
        return copy(seen = next)
    }

    fun persist(settings: SettingsRepository) {
        val saved = settings.update(Store.LIBRARY) {
            putString(PEER, peer)
            putLong(CURSOR, cursor)
            putStringSet(BINDINGS, bindings)
            putStringSet(SEEN, seen)
        }
        check(saved)
    }

    companion object {
        fun read(settings: SettingsRepository): NoteSubscription? {
            val peer = settings.getString(Store.LIBRARY, PEER) ?: return null
            return NoteSubscription(
                peer,
                settings.getLong(Store.LIBRARY, CURSOR),
                settings.getStringSet(Store.LIBRARY, BINDINGS),
                settings.getStringSet(Store.LIBRARY, SEEN),
            )
        }

        fun enabled(settings: SettingsRepository) = settings.contains(Store.LIBRARY, PEER)
    }
}

internal fun SettingsRepository.Editor.clearNoteSubscription() {
    remove(SYNC_PROGRESS)
    remove(PEER)
    remove(CURSOR)
    remove(BINDINGS)
    remove(SEEN)
}
