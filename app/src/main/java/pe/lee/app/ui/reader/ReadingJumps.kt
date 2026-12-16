package pe.lee.app.ui.reader

import androidx.compose.runtime.mutableStateListOf

/** Session-only history. Page turns and rejected jumps never evict a useful destination. */
internal class ReadingJumps<T : Any> {
    private val origins = mutableStateListOf<T>()

    val canReturn: Boolean get() = origins.isNotEmpty()

    fun jump(origin: T?, navigate: () -> Boolean) {
        if (navigate() && origin != null && origin != origins.lastOrNull()) {
            if (origins.size == MAX_JUMPS) origins.removeAt(0)
            origins.add(origin)
        }
    }

    fun goBack(navigate: (T) -> Boolean) {
        val target = origins.lastOrNull() ?: return
        if (navigate(target)) origins.removeAt(origins.lastIndex)
    }

    private companion object {
        const val MAX_JUMPS = 20
    }
}
