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
}
