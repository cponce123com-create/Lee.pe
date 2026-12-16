package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.LocalBackupMatcher
import pe.lee.app.data.local.LocalBackupSnapshot
import pe.lee.app.data.local.ReadingSessionEntity
import pe.lee.app.data.local.backupTargets
import pe.lee.app.data.local.planSessionRestores
import pe.lee.app.data.local.shouldRestorePosition

class BackupRestorePlanTest {
    private val book = BookEntity(id = "a", uri = "old", title = "Perú", format = "EPUB", importedAt = 1L)
    private val session = ReadingSessionEntity("2026-12-01", book.uri, 90L)
    private val links = mapOf(book.uri to "local")

    private fun targets(vararg books: BookEntity) = LocalBackupMatcher(books.toList()).plan(listOf(book)).backupTargets()

    @Test
    fun readingAndOrganizationUpdatesKeepApprovedIdentity() {
        val changed = book.copy(title = "Nuevo", lastOpenedAt = 2, isFavorite = true, readProgress = 0.4f)
        assertEquals(targets(book), targets(changed))
    }

    @Test
    fun rebindReplacementDeletionAndAmbiguityInvalidatePreview() {
        val local = book.copy(uri = "local")
        val preview = targets(local)
        assertNotEquals(preview, targets(local.copy(uri = "rebound")))
        assertNotEquals(preview, targets(local.copy(id = "another")))
        assertNotEquals(preview, targets())
        assertNotEquals(preview, targets(local, local.copy(id = "b", uri = "second")))
        assertNotEquals(preview, targets(book))
    }

    @Test
    fun sameCountsDoNotMakeDifferentEditionsEquivalent() {
        val snapshot = LocalBackupSnapshot(listOf(book), emptyList(), emptyList())
        val archive = LocalBackupArchive(snapshot, emptyMap(), null)
        val first = LocalBackupPreview(archive, targets(book.copy(uri = "one")))
        val second = LocalBackupPreview(archive, targets(book.copy(uri = "two")))
        assertEquals(1, first.titleMatches)
        assertEquals(first.titleMatches, second.titleMatches)
        assertNotEquals(first.targets, second.targets)
    }

    @Test
    fun reviewListsOnlyBooksMatchedByTitle() {
        val other = book.copy(id = "other", title = "Otro", uri = "different")
        val missing = book.copy(id = "missing", title = "Falta", uri = "missing")
        val saved = listOf(book, other, missing)
        val archive = LocalBackupArchive(LocalBackupSnapshot(saved, emptyList(), emptyList()), emptyMap(), null)
        val planned = LocalBackupMatcher(listOf(book, other.copy(uri = "local"))).plan(saved)
        val preview = LocalBackupPreview(archive, planned.backupTargets())
        assertEquals(listOf(other), preview.titleBooks)
        assertEquals(1, preview.exactMatches)
        assertEquals(1, preview.unavailable)
    }

    @Test
    fun repeatedSessionsWriteOnceAndUseMaximumInAnyOrder() {
        val records = listOf(session, session.copy(durationSeconds = 120), session.copy(durationSeconds = 100))
        val expected = session.copy(bookUri = "local", durationSeconds = 120)
        for (order in listOf(records, records.reversed())) {
            val updates = planSessionRestores(order, links, emptyList())
            assertEquals(expected, updates.single())
            assertTrue(planSessionRestores(order, links, updates.toList()).isEmpty())
        }
    }

    @Test
    fun ignoresUnavailableBooksAndProtectsLongerLocalSessions() {
        val local = session.copy(bookUri = "local", durationSeconds = 900)
        val records = listOf(session, session.copy(bookUri = "missing"))
        assertTrue(planSessionRestores(records, links, listOf(local)).isEmpty())
    }

    @Test
    fun daysAndBooksAreIndependent() {
        val next = session.copy(dayKey = "2026-12-02")
        val other = session.copy(bookUri = "other")
        val updated = planSessionRestores(listOf(session, next, other), links + ("other" to "second"), emptyList())
        assertEquals(setOf(session.copy(bookUri = "local"), next.copy(bookUri = "local"), other.copy(bookUri = "second")), updated.toSet())
    }

    @Test
    fun missingLocatorNeverErasesAUsableLocalPassage() {
        val local = book.copy(epubLocator = "chapter.xhtml", readProgress = .5f, lastOpenedAt = 10)
        val saved = book.copy(lastOpenedAt = 11, readProgress = .9f)
        assertFalse(shouldRestorePosition(saved, local))
        assertFalse(shouldRestorePosition(saved.copy(epubLocator = "  "), local))
        assertTrue(shouldRestorePosition(saved.copy(epubLocator = "other.xhtml"), local))
        assertFalse(shouldRestorePosition(saved.copy(lastOpenedAt = 9, epubLocator = "old.xhtml"), local))
    }

    @Test
    fun pdfAndLegacyProgressDoNotRequireAnEpubLocator() {
        val local = book.copy(format = "PDF", lastOpenedAt = 10, pdfPageIndex = 15)
        assertTrue(shouldRestorePosition(local.copy(lastOpenedAt = 11, pdfPageIndex = 2), local))
        assertFalse(shouldRestorePosition(local.copy(lastOpenedAt = 9, pdfPageIndex = 30), local))
        assertTrue(shouldRestorePosition(book.copy(readProgress = .4f), book))
        assertFalse(shouldRestorePosition(book, book))
    }
}
