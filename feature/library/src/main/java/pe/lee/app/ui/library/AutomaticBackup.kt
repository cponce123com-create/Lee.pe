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
                clearNoteSubscription()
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
            val tree = Uri.parse(folder)
            val adjusted = if (automaticBackupDue(last(settings), System.currentTimeMillis())) {
                val result = write(context, tree, repo, password(settings, folder))
                check(settings.update(Store.LIBRARY) { putLong(LAST, System.currentTimeMillis()) })
                result
            } else {
                null
            }
            NoteSubscription.read(settings)?.let { subscription ->
                importNew(context, tree, repo, settings, subscription)
            }
            adjusted
        }
    }

    private fun password(settings: SettingsRepository, folder: String): String {
        val secret = checkNotNull(settings.getString(Store.LIBRARY, SECRET))
        return credential.unlock(secret, folder)
    }

    private suspend fun importNew(
        context: Context,
        tree: Uri,
        repo: LocalBackupRepository,
        settings: SettingsRepository,
        subscription: NoteSubscription,
    ) {
        val peer = newestPeer(context.contentResolver, tree, deviceId(settings), subscription.peer) ?: return
        if (peer.created <= subscription.cursor) return
        val file = DocumentsContract.buildDocumentUriUsingTree(tree, peer.document)
        val preview = LocalLibraryBackup.preview(context, file, repo, password(settings, tree.toString()), encryptedOnly = true)
        check(preview.archive.exchangeFile == peer.name)
        val incoming = subscription.plan(preview)
        val next = subscription.advance(peer.created, incoming)
        val progress = if (settings.getBoolean(Store.LIBRARY, SYNC_PROGRESS)) {
            subscription.approvedBooks(preview)
        } else {
            emptySet()
        }
        repo.syncAnnotations(incoming, preview.targets, progress)
        next.persist(settings)
    }

    suspend fun subscribe(context: Context, review: ExchangeReview, repo: LocalBackupRepository) = withContext(Dispatchers.IO) {
        lock.withLock {
            val settings = SettingsRepository(context)
            check(enabled(settings) && review.sender.isNotEmpty() && review.preview.targets.isNotEmpty())
            val bindings = review.preview.syncBindings().values.toSet()
            val plan = NoteSubscription(review.sender, review.created, bindings, emptySet())
            plan.advance(review.created, review.preview.archive.snapshot)
                .rememberIds(repo.allAnnotations().map { it.id })
                .persist(settings)
        }
    }

    suspend fun unsubscribe(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            check(SettingsRepository(context).update(Store.LIBRARY) { clearNoteSubscription() })
        }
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
                val sender = if (preview.archive.exchangeFile == it.name) it.sender else ""
                reviewExchange(preview, it.created, repo.allAnnotations()).copy(sender = sender)
            }
            adjusted to review
        }
    }

    private suspend fun write(context: Context, folder: Uri, repo: LocalBackupRepository, password: String): Int {
        val settings = SettingsRepository(context)
        NoteSubscription.read(settings)?.rememberIds(repo.allAnnotations().map { it.id })?.persist(settings)
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val name = exchangeName(deviceId(settings), System.currentTimeMillis())
        val file = DocumentsContract.createDocument(context.contentResolver, parent, "application/vnd.leepe.backup", name)
            ?: throw IOException("Backup unavailable")
        return LocalLibraryBackup.save(context, file, repo, password, verify = true, exchangeFile = name)
    }
}

private const val DEVICE = "backup-installation-id"

private fun deviceId(settings: SettingsRepository): String {
    val stored = settings.getString(Store.LIBRARY, DEVICE)
    if (stored != null) return stored
    val id = UUID.randomUUID().toString()
    check(settings.update(Store.LIBRARY) { putString(DEVICE, id) })
    return id
}
