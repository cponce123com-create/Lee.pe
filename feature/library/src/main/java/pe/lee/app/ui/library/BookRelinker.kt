package pe.lee.app.ui.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pe.lee.app.data.local.OfflineBookStore
import pe.lee.app.data.repository.AudioProgressStore
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store
import pe.lee.app.data.repository.isBookPreference

/** Stage the new URI before Room switches ownership. Room queues cleanup of the old URI. */
internal object BookRelinker {
    private val mutex = Mutex()
    private const val STAGED_URI = "relink_staged_uri"
    private const val NEW_GRANT = "relink_new_grant"

    suspend fun recover(context: Context, viewModel: LibraryViewModel) = withContext(Dispatchers.IO) {
        mutex.withLock { finish(context, SettingsRepository(context)) { viewModel.findBook(it) != null } }
    }

    suspend fun relink(context: Context, viewModel: LibraryViewModel, book: LocalBook, destination: Uri, name: String) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val settings = SettingsRepository(context)
                check(finish(context, settings) { viewModel.findBook(it) != null })
                val old = book.uri.toString()
                val next = destination.toString()
                check(viewModel.findBookById(book.id)?.uri == old)
                val resolver = context.contentResolver
                resolver.openInputStream(destination).use { input -> require(input != null && input.read() >= 0) }
                if (old == next) {
                    resolver.takePersistableUriPermission(destination, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    return@withLock
                }
                check(viewModel.findBook(next) == null)
                check(next !in viewModel.pendingCleanupUris())
                // Never overwrite unowned local data or delete it during rollback.
                check(OfflineBookStore.findCopy(context, destination) == null)
                check(settings.all(Store.LIBRARY).keys.none { isBookPreference(it, next) })
                check(!settings.contains(Store.AUDIO_PROGRESS, AudioProgressStore.positionKey(next)))
                val newGrant = resolver.persistedUriPermissions.none { it.uri == destination && it.isReadPermission }
                check(
                    settings.update(Store.LIBRARY) {
                        putString(STAGED_URI, next)
                        putBoolean(NEW_GRANT, newGrant)
                    },
                )
                try {
                    resolver.takePersistableUriPermission(destination, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (OfflineBookStore.findCopy(context, book.uri) != null) {
                        OfflineBookStore.saveCopy(context, destination, name)
                    }
                    check(copyBookScopedPreferences(context, old, next))
                    if (settings.contains(Store.AUDIO_PROGRESS, AudioProgressStore.positionKey(old))) {
                        val position = AudioProgressStore.get(context, old)
                        check(settings.update(Store.AUDIO_PROGRESS) { putLong(AudioProgressStore.positionKey(next), position) })
                    }
                    check(viewModel.rebindUri(book.id, next))
                } finally {
                    withContext(NonCancellable) {
                        finish(context, settings) { viewModel.findBook(it) != null }
                    }
                }
                if (viewModel.findBook(old) == null) {
                    DeletedBookCleanup.complete(context, old, settings, viewModel::completeCleanup)
                }
                Unit
            }
        }

    internal suspend fun finish(context: Context, settings: SettingsRepository, owns: suspend (String) -> Boolean): Boolean {
        val staged = settings.getString(Store.LIBRARY, STAGED_URI)
        if (staged != null && !owns(staged)) {
            val uri = Uri.parse(staged)
            val cleaned = OfflineBookStore.deleteCopy(context, uri) &&
                AudioProgressStore.remove(context, staged) &&
                settings.removeBookScopedPreferences(staged)
            if (!cleaned) return false
            if (settings.getBoolean(Store.LIBRARY, NEW_GRANT)) {
                runCatching { context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
        }
        return staged == null ||
            settings.update(Store.LIBRARY) {
                remove(STAGED_URI)
                remove(NEW_GRANT)
            }
    }
}
