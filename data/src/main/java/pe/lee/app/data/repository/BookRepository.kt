package pe.lee.app.data.repository

import kotlinx.coroutines.flow.Flow
import pe.lee.app.data.local.BookDao
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.CollectionEntity
import pe.lee.core.domain.ReaderBook
import pe.lee.core.domain.ReaderBookRepository
import pe.lee.core.domain.ReadingProgress
import pe.lee.core.domain.library.UpdateBookProgressUseCase

class BookRepository(private val dao: BookDao, private val finished: ((String, Long) -> Unit)? = null) : ReaderBookRepository {
    private val updateProgress = UpdateBookProgressUseCase()
    fun observeBooks(): Flow<List<BookEntity>> = dao.observeAll()
    fun observeCollections(): Flow<List<CollectionEntity>> = dao.observeCollections()
    fun observeBookCollectionNames() = dao.observeBookCollectionNames()
    suspend fun findByUri(uri: String) = dao.findByUri(uri)
    suspend fun findById(id: String) = dao.findById(id)
    override suspend fun findReaderBook(uri: String): ReaderBook? = dao.findByUri(uri)?.let { book ->
        ReaderBook(
            id = book.id,
            uri = book.uri,
            title = book.title,
            format = book.format,
            readProgress = ReadingProgress.from(book.readProgress).fraction,
            epubLocator = book.epubLocator,
            pdfPageIndex = book.pdfPageIndex,
            lastOpenedAt = book.lastOpenedAt,
        )
    }
    suspend fun insertBooks(books: List<BookEntity>) = dao.insertAll(
        books.map { book ->
            book.copy(readProgress = ReadingProgress.from(book.readProgress).fraction)
        },
    )
    override suspend fun markOpened(uri: String, at: Long) = dao.markOpened(uri, at)
    override suspend fun saveEpubProgress(uri: String, locator: String, progress: Float, at: Long) {
        updateProgress(progress) { value ->
            val id = finishingId(uri, value)
            dao.saveEpubProgress(uri, locator, value, at)
            if (id != null) finished?.invoke(id, at)
        }
    }
    override suspend fun savePdfProgress(uri: String, page: Int, progress: Float, at: Long) {
        updateProgress(progress) { value ->
            val id = finishingId(uri, value)
            dao.savePdfProgress(uri, page, value, at)
            if (id != null) finished?.invoke(id, at)
        }
    }
    private suspend fun finishingId(uri: String, value: Float): String? {
        if (finished == null || value < 1f) return null
        return dao.findByUri(uri)?.takeIf { it.readProgress < 1f }?.id
    }
    suspend fun updateFavorite(uri: String, value: Boolean) = dao.updateFavorite(uri, value)
    suspend fun updateTitle(uri: String, title: String) = dao.updateTitle(uri, title)
    suspend fun updateCollection(uri: String, name: String?) = dao.updateCollection(uri, name)
    suspend fun collectionNamesForBook(uri: String) = dao.collectionNamesForBook(uri)
    suspend fun getCollections() = dao.getCollections()
    suspend fun moveCollection(id: Long, direction: Int) = dao.moveCollection(id, direction)
    suspend fun renameCollection(id: Long, name: String) = dao.renameCollection(id, name)
    suspend fun deleteCollection(id: Long) = dao.deleteCollection(id)
    suspend fun rebindUri(bookId: String, uri: String) = dao.rebindUri(bookId, uri)
    suspend fun deleteBook(uri: String) = dao.deleteByUri(uri)
    suspend fun pendingCleanupUris() = dao.pendingBookCleanupUris()
    suspend fun completeCleanup(uri: String) = dao.completeBookCleanup(uri)
}
