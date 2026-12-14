package pe.lee.app.data.local

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import pe.lee.app.data.storageDigest
import pe.lee.core.domain.StorageException

/**
 * Stores user-requested offline copies in app-private storage excluded from Android Auto Backup.
 * The original document URI remains the library key; these copies are only a playback source.
 */
object OfflineBookStore {
    const val EXTRA_COPY_URI = "pe.lee.app.library.OFFLINE_COPY_URI"

    private val RESERVED_EXTENSIONS = setOf("lock", "part")
    private const val DIRECTORY_NAME = "lee_pe_offline_books"

    // Keep memory bounded after importing or deleting thousands of different URIs.
    private const val LOCK_COUNT = 64
    private val saveLocks = Array(LOCK_COUNT) { ReentrantLock() }

    private fun lockFor(hash: String): ReentrantLock = saveLocks[(hash.hashCode() and Int.MAX_VALUE) % LOCK_COUNT]

    fun findCopy(context: Context, originalUri: Uri): File? = findCopies(context, listOf(originalUri))[originalUri.toString()]

    /**
     * Scans the private directory ONCE for the whole library, instead of
     * listFiles() once for each book (quadratic work with large collections).
     * Call from Dispatchers.IO: File metadata must not be read on the UI thread.
     */
    fun findCopies(context: Context, originalUris: Collection<Uri>): Map<String, File> {
        if (originalUris.isEmpty()) return emptyMap()
        val available = directory(context).listFiles()
            ?.asSequence()
            ?.filter { it.isFile && it.extension !in RESERVED_EXTENSIONS && it.length() > 0L }
            ?.mapNotNull { file ->
                val prefix = file.name.substringBefore('.', "")
                if (prefix.length == 64 && prefix.all { it in '0'..'9' || it in 'a'..'f' }) {
                    prefix to file
                } else {
                    null
                }
            }
            ?.toMap()
            .orEmpty()
        return buildMap {
            if (available.isNotEmpty()) {
                for (uri in originalUris) {
                    val key = uri.toString()
                    available[storageDigest(key)]?.let { put(key, it) }
                }
            }
        }
    }

    suspend fun saveCopy(context: Context, originalUri: Uri, displayName: String): File = withContext(Dispatchers.IO) {
        val contentHash = storageDigest(originalUri.toString())
        lockFor(contentHash).withLock {
            findCopy(context, originalUri)?.let { return@withContext it }

            val directory = directory(context)
            if (!directory.exists() && !directory.mkdirs()) {
                throw StorageException(StorageException.Reason.DIRECTORY_UNAVAILABLE)
            }
            val extension = displayName.substringAfterLast('.', "")
                .lowercase()
                .takeIf { it !in RESERVED_EXTENSIONS && it.matches(Regex("[a-z0-9]{1,8}")) }
                ?: "book"
            val target = File(directory, "$contentHash.$extension")
            val lockFile = File(directory, "$contentHash.lock")
            RandomAccessFile(lockFile, "rw").channel.use { channel ->
                channel.lock().use {
                    findCopy(context, originalUri)?.let { return@withContext it }
                    val sourceSize = querySourceSize(context, originalUri)
                    // Empty remnants are never a usable copy. Repair them under the URI lock.
                    if (target.exists() && target.length() == 0L && !target.delete()) {
                        throw StorageException(StorageException.Reason.FINALIZATION_FAILED)
                    }
                    val copyContext = coroutineContext
                    OfflineCopyWriter.write(
                        target = target,
                        sourceSize = sourceSize,
                        openSource = {
                            context.contentResolver.openInputStream(originalUri)
                                ?: throw StorageException(StorageException.Reason.SOURCE_UNAVAILABLE)
                        },
                        availableBytes = { StatFs(directory.absolutePath).availableBytes },
                        checkActive = { copyContext.ensureActive() },
                    )
                }
            }
        }
    }

    private fun querySourceSize(context: Context, originalUri: Uri): Long = context.contentResolver.query(
        originalUri,
        arrayOf(OpenableColumns.SIZE),
        null,
        null,
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else -1L
        } else {
            -1L
        }
    } ?: -1L

    fun deleteCopy(context: Context, originalUri: Uri): Boolean {
        val hash = storageDigest(originalUri.toString())
        return lockFor(hash).withLock {
            deleteFiles(context, "$hash.")
        }
    }

    private fun deleteFiles(context: Context, prefix: String): Boolean {
        val directory = directory(context)
        if (!directory.exists()) return true
        return directory.listFiles()
            ?.filter { it.isFile && it.name.startsWith(prefix) }
            ?.all { file -> !file.exists() || file.delete() } ?: false
    }

    /** Removes incomplete copies left behind by a force stop or power loss. */
    fun purgeOrphanedParts(context: Context) {
        val cutoff = System.currentTimeMillis() - ORPHAN_PART_MAX_AGE_MS
        directory(context).listFiles()
            ?.asSequence()
            ?.filter { it.isFile && it.name.endsWith(".part") && it.lastModified() < cutoff }
            ?.forEach(File::delete)
    }

    private fun directory(context: Context): File = File(context.applicationContext.noBackupFilesDir, DIRECTORY_NAME)

    private const val ORPHAN_PART_MAX_AGE_MS = 24 * 60 * 60 * 1000L
}
