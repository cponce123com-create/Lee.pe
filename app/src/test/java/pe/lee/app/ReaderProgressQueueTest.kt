package pe.lee.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderProgressQueueTest {
    @Test
    fun reopenIncludesAFlushSubmittedWhileWaiting() = runTest {
        val queue = ReaderProgressQueue(this)
        val release = CompletableDeferred<Unit>()
        val waiting = CompletableDeferred<Unit>()
        var stored = 0
        queue.submit("pdf") { release.await() }
        val reopened = async {
            waiting.complete(Unit)
            queue.awaitPending("pdf")
            stored
        }
        waiting.await()
        queue.submit("pdf") {
            delay(50)
            stored = 42
        }
        release.complete(Unit)
        assertEquals(42, reopened.await())
    }

    @Test
    fun hundredsOfSavesRemainOrderedAcrossBooks() = runTest {
        val queue = ReaderProgressQueue(this)
        val saved = List(5) { mutableListOf<Int>() }
        repeat(500) { index ->
            val book = index % saved.size
            queue.submit(book.toString()) {
                delay((index % 7).toLong())
                saved[book].add(index)
            }
        }
        saved.forEachIndexed { book, values ->
            queue.awaitPending(book.toString())
            assertEquals((book until 500 step saved.size).toList(), values)
        }
    }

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
