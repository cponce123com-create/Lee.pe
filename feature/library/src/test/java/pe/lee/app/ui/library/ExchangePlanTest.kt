package pe.lee.app.ui.library

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.app.data.local.BackupTarget
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.LocalBackupSnapshot
import pe.lee.app.data.local.ReadingAnnotationEntity

class ExchangePlanTest {
    private val device = UUID.randomUUID().toString()
    private val peer = UUID.randomUUID().toString()
    private val now = 1800000000000L

    @Test
    fun recognizesOnlyCompatiblePeerFilesAndNeverOverwritesSameMillisecond() {
        val name = exchangeName(peer, now)
        assertNotEquals(name, exchangeName(peer, now))
        assertEquals(ExchangeFile(name, "doc", now), exchangeCandidate(name, "doc", device))
        assertNull(exchangeCandidate(name, "doc", peer))
        assertNull(exchangeCandidate(name, "", device))
        assertNull(exchangeCandidate(name + ".partial", "doc", device))
        assertNull(exchangeCandidate(name.replace(peer, "-".repeat(36)), "doc", device))
        assertNull(exchangeCandidate("Lee.pe-2026-12-16-$peer.leepebackup", "doc", device))
    }

    @Test
    fun rebindsForComparisonAndOnlyImportsExplicitlySelectedNewIds() {
        val book = BookEntity(uri = "remote", title = "Libro", format = "PDF", importedAt = 1)
        val note = ReadingAnnotationEntity("one", book.uri, "NOTE", "{}", noteText = "texto", createdAt = 1)
        val second = note.copy(id = "two")
        val remote = listOf(note, second, note.copy(id = "same"), note.copy(id = "edited"), note.copy(id = "lost", bookUri = "gone"))
        val snapshot = LocalBackupSnapshot(listOf(book), remote, emptyList())
        val target = BackupTarget("id", "local")
        val preview = LocalBackupPreview(LocalBackupArchive(snapshot, emptyMap(), null), mapOf(book.uri to target))
        val local = note.copy(bookUri = target.uri)
        val existing = listOf(local.copy(id = "same"), local.copy(id = "edited", noteText = "cambio"))
        val review = reviewExchange(preview, now, existing)
        assertEquals(1, review.unchanged)
        assertEquals(1, review.conflicts)
        assertEquals(1, review.unmatched)
        assertEquals(listOf(note, second), review.additions)
        assertEquals(listOf(second), review.selected(setOf("edited", "two", "same", "lost")).annotations)
        assertTrue(review.selected(emptySet()).annotations.isEmpty())
        assertEquals("Libro", review.titles[book.uri])
    }

    @Test
    fun copiesOnlyExplicitlySelectedRevisionsOnceWithoutReplacingLocalText() {
        val book = BookEntity(uri = "remote", title = "Libro", format = "PDF", importedAt = 1)
        val note = ReadingAnnotationEntity("one", book.uri, "NOTE", "{}", noteText = "otra", createdAt = 1)
        val snapshot = LocalBackupSnapshot(listOf(book), listOf(note), emptyList())
        val target = BackupTarget("id", "local")
        val preview = LocalBackupPreview(LocalBackupArchive(snapshot, emptyMap(), null), mapOf(book.uri to target))
        val local = note.copy(bookUri = target.uri, noteText = "mía")
        val review = reviewExchange(preview, now, listOf(local))
        val alternative = review.alternatives.single().alternative
        assertEquals(local, review.alternatives.single().local)
        assertNotEquals(local.id, alternative.id)
        assertEquals(note.copy(id = alternative.id), alternative)
        assertTrue(review.selected(setOf(local.id)).annotations.isEmpty())
        assertEquals(listOf(alternative), review.selected(setOf(alternative.id)).annotations)
        val repeated = reviewExchange(preview, now, listOf(local, alternative.copy(bookUri = target.uri)))
        assertTrue(repeated.alternatives.isEmpty())
        assertEquals(alternative.id, note.copy(updatedAt = now, bookUri = "other").revisionCopy().id)
        assertNotEquals(alternative.id, note.copy(noteText = "diferente").revisionCopy().id)
    }

    @Test
    fun avoidsUnrelatedVersionsAndMetadataOnlyChanges() {
        val note = ReadingAnnotationEntity("one", "remote", "NOTE", "{}", noteText = "texto", createdAt = 1)
        val local = note.copy(bookUri = "here", noteText = "original")
        assertNull(noteConflict(local, note, "elsewhere"))
        assertNull(noteConflict(local, note.copy(kind = "BOOKMARK"), "here"))
        assertNull(noteConflict(local, note.copy(createdAt = 2), "here"))
        assertNull(noteConflict(local, local.copy(updatedAt = now), "here"))
        assertNotEquals(note.copy(noteText = "").revisionCopy().id, note.copy(noteText = null).revisionCopy().id)
    }
}
