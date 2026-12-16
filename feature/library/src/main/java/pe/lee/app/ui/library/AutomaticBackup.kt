package pe.lee.app.ui.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pe.lee.app.data.repository.LocalBackupRepository
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store

internal object AutomaticBackup {
    private const val DEVICE = "backup-installation-id"
    private const val FOLDER = "auto-backup-folder"
    private const val SECRET = "auto-backup-secret"
    private const val LAST = "auto-backup-last"
    private const val GRANT = "auto-backup-grant"
    private const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION
    private const val WRITE = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private val lock = Mutex()
    private val credential = BackupCredential("leepe.automatic-backup.v1")

    fun enabled(settings: SettingsRepository) = settings.contains(Store.LIBRARY, FOLDER)

    fun last(settings: SettingsRepository) = settings.getLong(Store.LIBRARY, LAST)

    suspend fun enable(context: Context, folder: Uri, password: String, repo: LocalBackupRepository) = withContext(Dispatchers.IO) {
        lock.withLock {
            val settings = SettingsRepository(context)
            require(!enabled(settings) && folder.scheme == "content" && DocumentsContract.isTreeUri(folder))
            val resolver = context.contentResolver
            val prior = resolver.persistedUriPermissions.firstOrNull { it.uri == folder }
            val flags = (if (prior?.isReadPermission == true) 0 else READ) or (if (prior?.isWritePermission == true) 0 else WRITE)
            val encrypted = credential.protect(password, folder.toString())
            resolver.takePersistableUriPermission(folder, READ or WRITE)
            var success = false
            try {
                val adjusted = write(context, folder, repo, password)
                success = settings.update(Store.LIBRARY) {
                    putString(FOLDER, folder.toString())
                    putString(SECRET, encrypted)
                    putInt(GRANT, flags)
                    putLong(LAST, System.currentTimeMillis())
                }
                check(success)
                adjusted
            } finally {
                if (!success && flags != 0) resolver.releasePersistableUriPermission(folder, flags)
            }
        }
    }

    suspend fun disable(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            val settings = SettingsRepository(context)
            val folder = settings.getString(Store.LIBRARY, FOLDER)
            val flags = settings.getInt(Store.LIBRARY, GRANT)
            val removed = settings.update(Store.LIBRARY) {
                remove(FOLDER)
                remove(SECRET)
                remove(LAST)
                remove(GRANT)
            }
            check(removed)
            credential.clear()
            if (folder != null && flags != 0) {
                runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(folder), flags) }
            }
            Unit
        }
    }

    suspend fun runIfDue(context: Context, repo: LocalBackupRepository): Int? = withContext(Dispatchers.IO) {
        lock.withLock {
            val settings = SettingsRepository(context)
            val folder = settings.getString(Store.LIBRARY, FOLDER) ?: return@withLock null
            if (!automaticBackupDue(last(settings), System.currentTimeMillis())) return@withLock null
            val secret = checkNotNull(settings.getString(Store.LIBRARY, SECRET))
            val result = write(context, Uri.parse(folder), repo, credential.unlock(secret, folder))
            check(settings.update(Store.LIBRARY) { putLong(LAST, System.currentTimeMillis()) })
            result
        }
    }

    private fun deviceId(settings: SettingsRepository): String {
        val stored = settings.getString(Store.LIBRARY, DEVICE)
        if (stored != null) return stored
        val id = UUID.randomUUID().toString()
        check(settings.update(Store.LIBRARY) { putString(DEVICE, id) })
        return id
    }

    suspend fun exchange(context: Context, repo: LocalBackupRepository): Pair<Int, ExchangeReview?> = withContext(Dispatchers.IO) {
        lock.withLock {
            val settings = SettingsRepository(context)
            val folder = checkNotNull(settings.getString(Store.LIBRARY, FOLDER))
            val secret = checkNotNull(settings.getString(Store.LIBRARY, SECRET))
            val password = credential.unlock(secret, folder)
            val tree = Uri.parse(folder)
            val peer = newestPeer(context.contentResolver, tree, deviceId(settings))
            val adjusted = write(context, tree, repo, password)
            check(settings.update(Store.LIBRARY) { putLong(LAST, System.currentTimeMillis()) })
            val review = peer?.let {
                val file = DocumentsContract.buildDocumentUriUsingTree(tree, it.document)
                val preview = LocalLibraryBackup.preview(context, file, repo, password, encryptedOnly = true)
                reviewExchange(preview, it.created, repo.allAnnotations())
            }
            adjusted to review
        }
    }

    private suspend fun write(context: Context, folder: Uri, repo: LocalBackupRepository, password: String): Int {
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val name = exchangeName(deviceId(SettingsRepository(context)), System.currentTimeMillis())
        val file = DocumentsContract.createDocument(context.contentResolver, parent, "application/vnd.leepe.backup", name)
            ?: throw IOException("Backup unavailable")
        return LocalLibraryBackup.save(context, file, repo, password, verify = true)
    }
}
