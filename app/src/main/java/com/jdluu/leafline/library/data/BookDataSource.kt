package com.jdluu.leafline.library.data

import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ReadingStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import com.jdluu.leafline.library.BookIdentity

interface BookDataSource {
    fun getAllBooks(): Flow<List<LibraryBook>>
    fun searchBooks(query: String): Flow<List<LibraryBook>>
    suspend fun getBookByStableId(stableId: String): LibraryBook?
    suspend fun getBookByFileHash(fileHash: String): LibraryBook?
    suspend fun getBookByFilePath(filePath: String): LibraryBook?

    /** The newest book stored for the publication [publicationId], in any file. */
    suspend fun getBookByPublication(publicationId: String): LibraryBook? =
        getAllBooks().first().firstOrNull { BookIdentity.publicationOf(it.stableId) == publicationId }
    suspend fun saveLastLocator(stableId: String, locatorJson: String?, readAtEpochMillis: Long?)
    suspend fun setKoreaderHash(stableId: String, koreaderHash: String?)
    suspend fun setCoverPath(stableId: String, coverPath: String?)
    suspend fun insert(book: LibraryBook): Long
    suspend fun update(book: LibraryBook)
    suspend fun delete(stableId: String)
    suspend fun setReadingStatus(stableId: String, status: ReadingStatus)
    suspend fun setRating(stableId: String, rating: Int?)
    suspend fun setTags(stableId: String, tags: List<String>)
    fun getRecentlyReadBooks(limit: Int = 10): Flow<List<LibraryBook>>
}
