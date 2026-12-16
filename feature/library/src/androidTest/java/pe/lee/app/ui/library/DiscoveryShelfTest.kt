package pe.lee.app.ui.library

import android.net.Uri
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryShelfTest {
    private val book = LocalBook("a", Uri.EMPTY, "Uno", "EPUB", false, 0L, null, 0f, "Lima", null)
    private val now = 30L * 86_400_000L

    private fun matches(idea: ShelfIdea, item: LocalBook = book) = shelfMatches(item, idea, setOf("Lima"), now)

    @Test
    fun unreadAndRelatedUseCollectionAndAge() {
        assertTrue(matches(ShelfIdea.RELATED))
        assertFalse(matches(ShelfIdea.RELATED, book.copy(isFavorite = true)))
        assertTrue(matches(ShelfIdea.FAVORITE, book.copy(isFavorite = true)))
        assertFalse(matches(ShelfIdea.LOOSE))
        assertTrue(matches(ShelfIdea.WAITING))
        assertFalse(matches(ShelfIdea.WAITING, book.copy(importedAt = 1L)))
        assertTrue(matches(ShelfIdea.DAILY))
    }

    @Test
    fun pausedAndOfflineRespectProgress() {
        assertFalse(matches(ShelfIdea.PAUSED, book.copy(readProgress = .5f)))
        assertFalse(matches(ShelfIdea.RELATED, book.copy(lastOpenedAt = now)))
        assertFalse(matches(ShelfIdea.READY, book.copy(readProgress = 1f, offlineCopyUri = Uri.EMPTY)))
        val reading = book.copy(lastOpenedAt = 0L, readProgress = .5f)
        assertTrue(matches(ShelfIdea.PAUSED, reading))
        assertFalse(matches(ShelfIdea.PAUSED, reading.copy(lastOpenedAt = now)))
        assertTrue(matches(ShelfIdea.MISSING, reading))
        assertTrue(matches(ShelfIdea.READY, reading.copy(offlineCopyUri = Uri.EMPTY)))
        assertTrue(matches(ShelfIdea.AGAIN, book.copy(isFavorite = true, readProgress = 1f)))
    }
}
