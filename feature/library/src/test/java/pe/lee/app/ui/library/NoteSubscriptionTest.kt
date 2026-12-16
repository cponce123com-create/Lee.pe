package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.app.data.local.BackupTarget
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.LocalBackupSnapshot
import pe.lee.app.data.local.ReadingAnnotationEntity

class NoteSubscriptionTest {
    private val book = BookEntity(uri = "remote", title = "Libro", format = "EPUB", importedAt = 1)
    private val note = ReadingAnnotationEntity("seen", book.uri, "NOTE", "{}", noteText = "texto", createdAt = 1)
    private val target = BackupTarget("local-id", "local")
    private val snapshot = LocalBackupSnapshot(listOf(book), listOf(note), emptyList())
    private val archive = LocalBackupArchive(snapshot, emptyMap(), null)
    private val preview = LocalBackupPreview(archive, mapOf(book.uri to target))
    private val initial = NoteSubscription("other", 10, preview.syncBindings().values.toSet(), emptySet())

    @Test
    fun laterSnapshotsNeverReintroduceSkippedOrPreviouslyImportedNotes() {
        val paired = initial.advance(10, snapshot)
        val newer = note.copy(id = "new", noteText = "otra")
        val incoming = snapshot.copy(annotations = listOf(note.copy(noteText = "editada"), newer))
        val review = preview.copy(archive = archive.copy(snapshot = incoming))
        val planned = paired.plan(review)
        assertEquals(listOf(newer), planned.annotations)
        val after = paired.advance(20, planned)
        assertTrue(after.plan(review).annotations.isEmpty())
        assertEquals(20L, after.advance(15, snapshot).cursor)
        assertTrue(paired.rememberIds(listOf("new")).plan(review).annotations.isEmpty())
    }

    @Test
    fun pairingNeverFollowsAReplacedBookOrDifferentEdition() {
        assertEquals(listOf(note), initial.plan(preview).annotations)
        for (replacement in listOf(target.copy(bookId = "other"), target.copy(uri = "relinked"))) {
            val changed = preview.copy(targets = mapOf(book.uri to replacement))
            assertTrue(initial.plan(changed).annotations.isEmpty())
        }
        val renamed = snapshot.copy(books = listOf(book.copy(title = "Segunda edición")))
        assertTrue(initial.plan(preview.copy(archive = archive.copy(snapshot = renamed))).annotations.isEmpty())
        assertTrue(initial.plan(preview.copy(targets = emptyMap())).annotations.isEmpty())
    }

    @Test
    fun receiverFiltersByInstallationAndAuthenticatedFilename() {
        val sender = "695cac15-d63b-44c1-87c9-21b76fda1e20"
        val name = exchangeName(sender, 1800000000000L)
        val peer = checkNotNull(exchangeCandidate(name, "file", "here"))
        assertEquals(sender, peer.sender)
        val bytes = LocalLibraryBackup.encode(snapshot, emptyMap<String, Any>(), emptyMap<String, Any>(), 30, "test-key", name)
        assertEquals(name, LocalLibraryBackup.decode(bytes, "test-key").exchangeFile)
    }
}
