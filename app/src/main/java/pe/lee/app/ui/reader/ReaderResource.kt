package pe.lee.app.ui.reader

import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Only transfer ownership after the caller resumes. Cancellation can discard an IO result in transit. */
internal suspend fun <S : Any, R : Any> openReaderResource(
    original: S,
    offline: S?,
    release: (R) -> Unit,
    open: suspend (S) -> R,
): R {
    var pending: R? = null
    return try {
        val result = withContext(Dispatchers.IO) {
            val resource = if (offline == null || offline == original) {
                open(original)
            } else {
                try {
                    open(offline)
                } catch (_: IOException) {
                    coroutineContext.ensureActive()
                    open(original)
                } catch (_: SecurityException) {
                    coroutineContext.ensureActive()
                    open(original)
                }
            }
            pending = resource
            coroutineContext.ensureActive()
            resource
        }
        pending = null
        result
    } finally {
        pending?.let(release)
    }
}
