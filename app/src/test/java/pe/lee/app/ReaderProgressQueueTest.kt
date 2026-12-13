package pe.lee.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderProgressQueueTest {
    @Test
    fun immediateReopenWaitsForBothWritesInSubmissionOrder() = runTest {
        val queue = ReaderProgressQueue(this)
        val stored = mutableListOf<String>()
        queue.submit("epub") {
            delay(100)
            stored.add("first")
        }
        queue.submit("epub") { stored.add("last") }
        queue.awaitPending("epub")
        assertEquals(listOf("first", "last"), stored)
    }

    @Test
    fun blockedBookDoesNotDelayOpeningAnotherBook() = runTest {
        val gate = CompletableDeferred<Unit>()
        val queue = ReaderProgressQueue(this)
        var saved = false
        queue.submit("slow") { gate.await() }
        queue.submit("pdf") { saved = true }
        queue.awaitPending("pdf")
        assertTrue(saved)
        gate.complete(Unit)
        queue.awaitPending("slow")
    }

    @Test
    fun olderCompletionDoesNotForgetANewerPendingSave() = runTest {
        val queue = ReaderProgressQueue(this)
        var page = 0
        val started = CompletableDeferred<Unit>()
        queue.submit("pdf") { page = 1 }
        queue.submit("pdf") {
            started.complete(Unit)
            delay(100)
            page = 2
        }
        started.await()
        assertEquals(1, page)
        queue.awaitPending("pdf")
        assertEquals(2, page)
    }
}
