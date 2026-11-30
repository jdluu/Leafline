package com.jdluu.leafline.sync

import android.content.Context
import android.content.SharedPreferences
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.LibrarySortStore
import java.util.UUID

/** Where a book's progress was last sent. Each destination keeps its own watermark. */
enum class SyncDestination(val keyPrefix: String) {
    KOREADER("koreader"),
    HARDCOVER("hardcover")
}

/** Key-value storage behind [SyncPushWatermarks], so the policy tests without Android. */
interface WatermarkStorage {
    fun get(key: String): Long?
    fun put(key: String, value: Long)
}

/**
 * Remembers when each book's progress last reached each destination, so the hourly
 * background push only sends books read since then.
 *
 * Re-sending unchanged books stamped with the current time made this device look like
 * the most recent reader on the server, which overwrote newer progress from other
 * devices and spent Hardcover's rate limit on books nobody had opened.
 */
class SyncPushWatermarks(private val storage: WatermarkStorage) {

    /** Books with a reading position that changed after their last push to [destination]. */
    fun booksToPush(destination: SyncDestination, books: List<LibraryBook>): List<LibraryBook> =
        books.filter { book ->
            val lastRead = book.lastReadAtEpochMillis ?: return@filter false
            book.lastLocatorJson != null &&
                lastRead > (storage.get(key(destination, book.stableId)) ?: Long.MIN_VALUE)
        }

    /** Records that [stableId]'s progress as of [atEpochMillis] reached [destination]. */
    fun markPushed(destination: SyncDestination, stableId: String, atEpochMillis: Long) {
        val key = key(destination, stableId)
        val previous = storage.get(key) ?: Long.MIN_VALUE
        if (atEpochMillis > previous) storage.put(key, atEpochMillis)
    }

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

/**
 * The single device id this install reports to sync servers. The reader and the
 * background worker used to keep separate ids in separate files, so one install
 * showed up as two devices.
 */
object SyncDeviceId {
    private const val KEY = "sync_device_id"

    fun get(context: Context): String = resolve(
        primary = context.getSharedPreferences(LibrarySortStore.PREFS_NAME, Context.MODE_PRIVATE),
        legacyWorker = context.getSharedPreferences("sync_prefs", Context.MODE_PRIVATE)
    )

    /** Prefers the reader's id, then the worker's, and stores whichever wins in [primary]. */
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
