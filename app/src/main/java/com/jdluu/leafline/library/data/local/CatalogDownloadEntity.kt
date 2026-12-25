package com.jdluu.leafline.library.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "catalog_downloads")
data class CatalogDownloadEntity(
    @PrimaryKey val downloadUrl: String,
    val catalogId: String?,
    val title: String,
    val author: String?,
    val coverUrl: String?,
    val queuedAt: Long,
    val state: String = STATE_WAITING,
    val attempts: Int = 0,
    val failure: String? = null,
    val failureMessage: String? = null,
    val bookStableId: String? = null
) {
    companion object {
        const val STATE_WAITING = "waiting"
        const val STATE_FAILED = "failed"
        const val STATE_DONE = "done"
    }
}
