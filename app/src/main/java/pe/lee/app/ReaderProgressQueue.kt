package pe.lee.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A reopened book waits for its own pending saves, including the last checkpoint from a previous activity. */
internal class ReaderProgressQueue(private val scope: CoroutineScope) {
    private val pending = mutableMapOf<String, Job>()

    fun submit(uri: String, save: suspend () -> Unit) {
        val job = synchronized(pending) {
            val previous = pending[uri]
            scope.launch {
                previous?.join()
                save()
            }.also { pending[uri] = it }
        }
        job.invokeOnCompletion {
            synchronized(pending) {
                pending.remove(uri, job)
            }
        }
    }

    suspend fun awaitPending(uri: String) {
        val job = synchronized(pending) { pending[uri] }
        job?.join()
    }
}
