package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.app.data.local.BackupTarget
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.LocalBackupSnapshot
import pe.lee.app.data.local.ReadingAnnotationEntity
import pe.lee.app.data.local.shouldAdvanceReading

class ProgressTransferTest {
    private val book = BookEntity(uri = "a", title = "Libro", format = "PDF", importedAt = 1, lastOpenedAt = 10, readProgress = .2f)
    private val newer = book.copy(lastOpenedAt = 11, readProgress = .4f, pdfPageIndex = 4)

    @Test
    fun onlyForwardProgressFromTheSameFormatAndANewerSession() {
        assertTrue(shouldAdvanceReading(newer, book, 11))
        assertFalse(shouldAdvanceReading(newer, book, 10))
        assertFalse(shouldAdvanceReading(newer.copy(lastOpenedAt = null), book, 20))
        assertFalse(shouldAdvanceReading(newer.copy(lastOpenedAt = 10), book, 20))
        assertFalse(shouldAdvanceReading(newer.copy(pdfPageIndex = 0), book, 20))
        assertFalse(shouldAdvanceReading(newer.copy(readProgress = .1f), book, 20))
        assertFalse(shouldAdvanceReading(newer.copy(readProgress = Float.NaN), book, 20))
        assertFalse(shouldAdvanceReading(newer.copy(format = "EPUB"), book, 20))
        assertFalse(shouldAdvanceReading(newer.copy(format = "Audio"), book.copy(format = "Audio"), 20))
        val epub = book.copy(format = "EPUB")
        assertFalse(shouldAdvanceReading(newer.copy(format = "EPUB"), epub, 20))
        assertTrue(shouldAdvanceReading(newer.copy(format = "EPUB", epubLocator = "chapter"), epub, 20))
    }

    @Test
    fun twoDevicesDoNotEchoSeenNotesOrTransferUnapprovedBooks() {
        val second = book.copy(uri = "b", title = "Segundo")
        val note = ReadingAnnotationEntity("one", "a", "NOTE", "{}", createdAt = 10)
        val snapshot = LocalBackupSnapshot(listOf(book, second), listOf(note, note.copy(id = "two", bookUri = "b")), emptyList())
        val archive = LocalBackupArchive(snapshot, emptyMap(), null)
        val target = BackupTarget("id", "local")
        val preview = LocalBackupPreview(archive, mapOf("a" to target))
        val paired = NoteSubscription("peer", 10, preview.syncBindings().values.toSet(), emptySet())
        val changed = preview.copy(targets = mapOf("a" to target, "b" to BackupTarget("second", "other")))
        assertEquals(setOf("a"), paired.approvedBooks(changed))
        val accepted = paired.plan(changed)
        assertEquals(listOf(note), accepted.annotations)
        assertTrue(paired.advance(11, accepted).plan(changed).annotations.isEmpty())
        assertTrue(paired.approvedBooks(preview.copy(targets = emptyMap())).isEmpty())
        assertFalse(reviewExchange(preview, 10, emptyList()).canPair)
        assertTrue(reviewExchange(preview, 10, emptyList()).copy(sender = "peer").canPair)
    }
}
