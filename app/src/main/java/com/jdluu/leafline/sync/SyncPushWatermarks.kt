package com.jdluu.leafline.sync

import android.content.Context
import android.content.SharedPreferences
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.LibrarySortStore
import com.jdluu.leafline.library.ReadingStatus
import java.util.UUID

enum class SyncDestination(val keyPrefix: String) {
    KOREADER("koreader"),
    HARDCOVER("hardcover")
}

interface WatermarkStorage {
    fun get(key: String): Long?
    fun put(key: String, value: Long)
}

class SyncPushWatermarks(private val storage: WatermarkStorage) {

    fun booksToPush(destination: SyncDestination, books: List<LibraryBook>): List<LibraryBook> =
        books.filter { book ->
            val changedAt = changedAt(destination, book) ?: return@filter false
            changedAt > (storage.get(key(destination, book.stableId)) ?: Long.MIN_VALUE)
        }

    fun changedAt(destination: SyncDestination, book: LibraryBook): Long? {
        val readAt = book.lastReadAtEpochMillis.takeIf { book.lastLocatorJson != null }
        val finishedAt = if (
            destination == SyncDestination.HARDCOVER && book.readingStatus == ReadingStatus.FINISHED
        ) {
            storage.get(finishedKey(book.stableId))
        } else {
            null
        }
        return listOfNotNull(readAt, finishedAt).maxOrNull()
    }

    fun markFinishedInLibrary(stableId: String, atEpochMillis: Long) {
        storage.put(finishedKey(stableId), atEpochMillis)
    }

    fun markPushed(destination: SyncDestination, stableId: String, atEpochMillis: Long) {
        val key = key(destination, stableId)
        val previous = storage.get(key) ?: Long.MIN_VALUE
        if (atEpochMillis > previous) storage.put(key, atEpochMillis)
    }

    private fun finishedKey(stableId: String) = "finished:$stableId"

    private fun key(destination: SyncDestination, stableId: String) =
        "${destination.keyPrefix}:$stableId"

    companion object {
        private const val PREFS_NAME = "sync_push_watermarks"

        fun fromContext(context: Context): SyncPushWatermarks {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return SyncPushWatermarks(SharedPreferencesWatermarkStorage(prefs))
        }
    }
}

private class SharedPreferencesWatermarkStorage(
    private val prefs: SharedPreferences
) : WatermarkStorage {
    override fun get(key: String): Long? =
        if (prefs.contains(key)) prefs.getLong(key, 0L) else null

    override fun put(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }
}

object SyncDeviceId {
    private const val KEY = "sync_device_id"

    fun get(context: Context): String = resolve(
        primary = context.getSharedPreferences(LibrarySortStore.PREFS_NAME, Context.MODE_PRIVATE),
        legacyWorker = context.getSharedPreferences("sync_prefs", Context.MODE_PRIVATE)
    )

    internal fun resolve(
        primary: SharedPreferences,
        legacyWorker: SharedPreferences,
        newId: () -> String = { UUID.randomUUID().toString() }
    ): String {
        primary.getString(KEY, null)?.let { return it }
        val id = legacyWorker.getString(KEY, null) ?: newId()
        primary.edit().putString(KEY, id).apply()
        return id
    }
}
