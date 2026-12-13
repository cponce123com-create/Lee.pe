package pe.lee.app.ui.library

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CoverLoadGateTest {
    @Test(timeout = 5_000)
    fun duplicateWaitsForCachedResultWhileAnotherBookLoads() = runBlocking {
        val gate = CoverLoadGate()
        val release = CompletableDeferred<Unit>()
        var cached: String? = null
        val first = async(start = CoroutineStart.UNDISPATCHED) {
            gate.withKey("book") {
                release.await()
                cached = "cover"
            }
        }
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            gate.withKey("book") { cached ?: "duplicate" }
        }
        assertFalse(second.isCompleted)
        assertEquals("other", gate.withKey("other") { "other" })
        release.complete(Unit)
        first.await()
        assertEquals("cover", second.await())
    }

    @Test(timeout = 5_000)
    fun cancellingWaiterAndOwnerAllowsRetry() = runBlocking {
        val gate = CoverLoadGate()
        val release = CompletableDeferred<Unit>()
        val owner = async(start = CoroutineStart.UNDISPATCHED) { gate.withKey("book") { release.await() } }
        val waiter = async(start = CoroutineStart.UNDISPATCHED) { gate.withKey("book") { release.await() } }
        waiter.cancelAndJoin()
        owner.cancelAndJoin()
        assertEquals("retry", gate.withKey("book") { "retry" })
    }
}
