package com.jdluu.leafline.library.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY addedAtEpochMillis DESC")
    fun getAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY addedAtEpochMillis DESC")
    suspend fun getAllBooksList(): List<BookEntity>

    /**
     * Use the `searchBooks(query)` extension, which builds these escaped
     * patterns; see [BookSearchPattern].
     */
    @Query(
        "SELECT * FROM books " +
            "WHERE title LIKE :pattern ESCAPE '\\' " +
            "OR series LIKE :pattern ESCAPE '\\' " +
            "OR authors LIKE :jsonPattern ESCAPE '\\' OR authors LIKE :legacyJsonPattern ESCAPE '\\' " +
            "OR tags LIKE :jsonPattern ESCAPE '\\' OR tags LIKE :legacyJsonPattern ESCAPE '\\' " +
            "ORDER BY addedAtEpochMillis DESC"
    )
    fun searchBooksMatching(
        pattern: String,
        jsonPattern: String,
        legacyJsonPattern: String,
    ): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE stableId = :stableId LIMIT 1")
    suspend fun getBookByStableId(stableId: String): BookEntity?

    @Query("SELECT * FROM books WHERE fileHash = :fileHash LIMIT 1")
    suspend fun getBookByFileHash(fileHash: String): BookEntity?

    /** [pattern] is a LIKE pattern that escapes with a backslash. Newest first. */
    @Query("SELECT * FROM books WHERE stableId LIKE :pattern ESCAPE '\\' ORDER BY addedAtEpochMillis DESC")
    suspend fun getBooksWithStableIdLike(pattern: String): List<BookEntity>

    @Query("SELECT * FROM books WHERE filePath = :filePath LIMIT 1")
    suspend fun getBookByFilePath(filePath: String): BookEntity?

    @Query("UPDATE books SET lastLocatorJson = :locatorJson, lastReadAtEpochMillis = :readAtEpochMillis WHERE stableId = :stableId")
    suspend fun updateLastLocator(stableId: String, locatorJson: String?, readAtEpochMillis: Long?)

    @Query("UPDATE books SET koreaderHash = :koreaderHash WHERE stableId = :stableId")
    suspend fun setKoreaderHash(stableId: String, koreaderHash: String?)

    @Query("UPDATE books SET coverPath = :coverPath WHERE stableId = :stableId")
    suspend fun setCoverPath(stableId: String, coverPath: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(book: BookEntity): Long

    @Update
    suspend fun update(book: BookEntity)

    @Query("DELETE FROM books WHERE stableId = :stableId")
    suspend fun delete(stableId: String): Int

    @Query("UPDATE books SET readingStatus = :readingStatus WHERE stableId = :stableId")
    suspend fun setReadingStatus(stableId: String, readingStatus: String)

    @Query("UPDATE books SET rating = :rating WHERE stableId = :stableId")
    suspend fun setRating(stableId: String, rating: Int?)

    @Query("UPDATE books SET tags = :tags WHERE stableId = :stableId")
    suspend fun setTags(stableId: String, tags: List<String>)

    @Query("UPDATE books SET series = :series, seriesIndex = :seriesIndex WHERE stableId = :stableId")
    suspend fun setSeries(stableId: String, series: String?, seriesIndex: Float?)

    @Query("SELECT * FROM books WHERE lastLocatorJson IS NOT NULL AND readingStatus = 'reading' ORDER BY lastReadAtEpochMillis DESC LIMIT :limit")
    fun getRecentlyReadBooks(limit: Int = 10): Flow<List<BookEntity>>
}
