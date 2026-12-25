package com.jdluu.leafline.library.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDownloadDao {
    @Query(
        "SELECT * FROM catalog_downloads " +
            "WHERE state != 'done' OR bookStableId IN (SELECT stableId FROM books) ORDER BY queuedAt, rowid"
    )
    fun observeAll(): Flow<List<CatalogDownloadEntity>>

    @Query("SELECT * FROM catalog_downloads WHERE downloadUrl = :url")
    suspend fun get(url: String): CatalogDownloadEntity?

    @Query("SELECT downloadUrl FROM catalog_downloads")
    suspend fun urls(): List<String>

    @Query("SELECT downloadUrl FROM catalog_downloads WHERE state != 'done' AND catalogId = :catalogId")
    suspend fun unfinishedUrls(catalogId: String): List<String>

    @Query("SELECT * FROM catalog_downloads WHERE state = 'waiting' ORDER BY queuedAt, rowid")
    suspend fun waiting(): List<CatalogDownloadEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rows: List<CatalogDownloadEntity>)

    @Query("DELETE FROM catalog_downloads WHERE downloadUrl = :url AND state != 'waiting'")
    suspend fun deleteSettled(url: String)

    @Query(
        "DELETE FROM catalog_downloads WHERE state = 'done' " +
            "AND NOT EXISTS (SELECT 1 FROM catalog_downloads WHERE state = 'waiting')"
    )
    suspend fun clearFinishedBatch()

    @Transaction
    suspend fun enqueue(rows: List<CatalogDownloadEntity>) {
        clearFinishedBatch()
        rows.forEach { deleteSettled(it.downloadUrl) }
        insert(rows)
    }

    @Query(
        "UPDATE catalog_downloads SET state = 'done', bookStableId = :bookStableId, failure = NULL, " +
            "failureMessage = NULL WHERE downloadUrl = :url"
    )
    suspend fun markDone(url: String, bookStableId: String)

    @Query(
        "UPDATE catalog_downloads SET state = 'failed', failure = :failure, failureMessage = :message " +
            "WHERE downloadUrl = :url"
    )
    suspend fun markFailed(url: String, failure: String, message: String?)

    @Query("UPDATE catalog_downloads SET attempts = :attempts WHERE downloadUrl = :url")
    suspend fun setAttempts(url: String, attempts: Int)

    @Query(
        "UPDATE catalog_downloads SET attempts = MAX(attempts, :attempts) " +
            "WHERE state = 'waiting' AND catalogId IS :catalogId"
    )
    suspend fun raiseAttempts(catalogId: String?, attempts: Int)

    @Query(
        "UPDATE catalog_downloads SET state = 'failed', failure = :failure, failureMessage = :message " +
            "WHERE state = 'waiting' AND attempts >= :limit AND catalogId IS :catalogId"
    )
    suspend fun failExhausted(catalogId: String?, limit: Int, failure: String, message: String?)

    @Query(
        "UPDATE catalog_downloads SET state = 'waiting', attempts = 0, failure = NULL, failureMessage = NULL " +
            "WHERE state = 'failed'"
    )
    suspend fun retryFailed()

    @Query("DELETE FROM catalog_downloads WHERE downloadUrl = :url")
    suspend fun delete(url: String)

    @Query("DELETE FROM catalog_downloads WHERE state = 'waiting'")
    suspend fun deleteWaiting()

    @Query("DELETE FROM catalog_downloads WHERE state != 'waiting'")
    suspend fun deleteSettled()
}
