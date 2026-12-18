@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount

class PortraitReadingTest {
    @Test
    fun savedSpreadNeverChangesVerticalReadingOrFontSize() {
        val saved = EpubPreferences(columnCount = ColumnCount.TWO, fontSize = 1.75)
        assertEquals(saved.copy(columnCount = ColumnCount.ONE), singlePage(saved))
        assertEquals(ColumnCount.ONE, singlePage(saved.copy(scroll = true)).columnCount)
    }

    @Test
    fun cacheRejectsHeavyPagesAndNeverReturnsTheWrongPage() {
        val cache = PreviousPage<String>()
        cache.save(3, "a", 20, 10)
        assertEquals("a", cache.take(3))
        assertNull(cache.take(3))
        cache.save(2, "b", 21, 10)
        assertNull(cache.take(2))
        cache.save(4, "c", 10, 10)
        assertNull(cache.take(5))
        cache.clear()
        assertNull(cache.take(4))
    }
}
