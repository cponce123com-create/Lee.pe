package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingJumpsTest {
    @Test
    fun failedJumpsAndDuplicateOriginsDoNotBuryThePreviousPosition() {
        val history = ReadingJumps<String>()
        history.jump(null) { true }
        history.jump("missing") { false }
        assertFalse(history.canReturn)
        history.jump("start") { true }
        history.jump("start") { true }
        history.goBack { false }
        assertTrue(history.canReturn)
        history.goBack {
            assertEquals("start", it)
            true
        }
        assertFalse(history.canReturn)
        history.goBack { error("Empty history") }
    }

    @Test
    fun historyKeepsTwentyLatestInReverseOrder() {
        val history = ReadingJumps<Int>()
        repeat(50) { history.jump(it) { true } }
        val returned = mutableListOf<Int>()
        while (history.canReturn) history.goBack { returned.add(it) }
        assertEquals((49 downTo 30).toList(), returned)
    }
}
