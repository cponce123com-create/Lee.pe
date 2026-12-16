package pe.lee.app.data.repository

import pe.lee.app.data.local.BackupTarget
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.LocalBackupDao
import pe.lee.app.data.local.LocalBackupMergeReport
import pe.lee.app.data.local.LocalBackupSnapshot

class LocalBackupRepository(private val dao: LocalBackupDao) {
    suspend fun snapshot(): LocalBackupSnapshot = dao.snapshot()
    suspend fun allBooks(): List<BookEntity> = dao.allBooks()
    suspend fun allAnnotations() = dao.allAnnotations()
    suspend fun syncAnnotations(snapshot: LocalBackupSnapshot, expected: Map<String, BackupTarget>, progress: Set<String> = emptySet()) =
        dao.syncAnnotations(snapshot, expected, progress)

    suspend fun merge(snapshot: LocalBackupSnapshot, expectedTargets: Map<String, BackupTarget>? = null): LocalBackupMergeReport =
        dao.merge(snapshot, expectedTargets)
}
