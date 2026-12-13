package pe.lee.app.ui.library

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Serialize cache checks and rendering for one URI, without holding a renderer permit while waiting. */
class CoverLoadGate {
    private class Entry {
        val lock = Mutex()
        var users = 0
    }

    private val entries = mutableMapOf<String, Entry>()

    suspend fun <T> withKey(key: String, load: suspend () -> T): T {
        val entry = synchronized(entries) {
            entries.getOrPut(key) { Entry() }.also { it.users++ }
        }
        try {
            return entry.lock.withLock { load() }
        } finally {
            synchronized(entries) {
                entry.users--
                if (entry.users == 0) entries.remove(key)
            }
        }
    }
}
