package com.jdluu.leafline.library.data.local

import androidx.room.withTransaction
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.library.data.BookDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomBookDataSource(
    private val database: LeaflineDatabase
) : BookDataSource {

    override fun getAllBooks(): Flow<List<LibraryBook>> {
        return database.bookDao().getAllBooks().map { entities ->
            entities.map { BookEntity.toLibraryBook(it) }
        }
    }

    override fun getRecentlyReadBooks(limit: Int): Flow<List<LibraryBook>> {
        return database.bookDao().getRecentlyReadBooks(limit).map { entities ->
            entities.map { BookEntity.toLibraryBook(it) }
        }
    }

    override fun searchBooks(query: String): Flow<List<LibraryBook>> {
        return database.bookDao().searchBooks(query).map { entities ->
            entities.map { BookEntity.toLibraryBook(it) }
        }
    }

    override suspend fun getBookByStableId(stableId: String): LibraryBook? {
        return database.bookDao().getBookByStableId(stableId)?.let { BookEntity.toLibraryBook(it) }
    }

    override suspend fun getBookByFileHash(fileHash: String): LibraryBook? {
        return database.bookDao().getBookByFileHash(fileHash)?.let { BookEntity.toLibraryBook(it) }
    }

    override suspend fun getBookByPublication(publicationId: String): LibraryBook? {
        val prefix = BookIdentity.publicationPrefix(publicationId)
        val pattern = BookSearchPattern.escapeLike(prefix) + "%"
        // LIKE ignores ASCII case, so the exact identifier is checked here.
        return database.bookDao().getBooksWithStableIdLike(pattern)
            .firstOrNull { BookIdentity.publicationOf(it.stableId) == publicationId }
            ?.let { BookEntity.toLibraryBook(it) }
    }

    override suspend fun getBookByFilePath(filePath: String): LibraryBook? {
        return database.bookDao().getBookByFilePath(filePath)?.let { BookEntity.toLibraryBook(it) }
    }

    override suspend fun saveLastLocator(stableId: String, locatorJson: String?, readAtEpochMillis: Long?) {
        database.bookDao().updateLastLocator(stableId, locatorJson, readAtEpochMillis)
    }

    override suspend fun setKoreaderHash(stableId: String, koreaderHash: String?) {
        database.bookDao().setKoreaderHash(stableId, koreaderHash)
    }

    override suspend fun setCoverPath(stableId: String, coverPath: String?) {
        database.bookDao().setCoverPath(stableId, coverPath)
    }

    override suspend fun insert(book: LibraryBook): Long {
        return database.bookDao().insert(BookEntity.fromLibraryBook(book))
    }

    override suspend fun update(book: LibraryBook) {
        database.bookDao().update(BookEntity.fromLibraryBook(book))
    }

    override suspend fun delete(stableId: String) {
        database.withTransaction {
            database.bookmarkDao().deleteForBook(stableId)
            database.annotationDao().deleteForBook(stableId)
            database.collectionDao().removeBookFromAllCollections(stableId)
            database.readingSessionDao().deleteForBook(stableId)
            database.bookDao().delete(stableId)
        }
    }

    override suspend fun setReadingStatus(stableId: String, status: ReadingStatus) {
        database.bookDao().setReadingStatus(stableId, status.dbValue)
    }

    override suspend fun setRating(stableId: String, rating: Int?) {
        database.bookDao().setRating(stableId, rating)
    }

    override suspend fun setTags(stableId: String, tags: List<String>) {
        database.bookDao().setTags(stableId, tags)
    }
}
