package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingVisibilityTest {
    private val events = mutableListOf<Boolean>()
    private val visibility = ReadingVisibility { events.add(it) }

    @Test
    fun resumingDuringLoadOrFailureDoesNotStartTimer() {
        visibility.setResumed(true)
        visibility.setReadable(false)
        visibility.setResumed(false)
        visibility.setResumed(true)
        assertTrue(events.isEmpty())
    }

    @Test
    fun loadFinishingInBackgroundWaitsForResume() {
        visibility.setResumed(true)
        visibility.setResumed(false)
        visibility.setReadable(true)
        assertTrue(events.isEmpty())
        visibility.setResumed(true)
        assertEquals(listOf(true), events)
    }

    @Test
    fun duplicateNotificationsNeverStartTwoTimers() {
        visibility.setReadable(true)
        repeat(2) { visibility.setResumed(true) }
        visibility.setReadable(true)
        repeat(2) { visibility.setResumed(false) }
        visibility.setResumed(true)
        assertEquals(listOf(true, false, true), events)
    }

    @Test
    fun failureStopsTimeUntilSuccessfulRetry() {
        visibility.setResumed(true)
        visibility.setReadable(true)
        visibility.setReadable(false)
        visibility.setResumed(false)
        visibility.setResumed(true)
        assertEquals(listOf(true, false), events)
        visibility.setReadable(true)
        assertEquals(listOf(true, false, true), events)
    }
}
