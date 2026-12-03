package com.jdluu.leafline.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ReadingStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class MapStorage : WatermarkStorage {
    val values = mutableMapOf<String, Long>()
    override fun get(key: String): Long? = values[key]
    override fun put(key: String, value: Long) {
        values[key] = value
    }
}

private fun book(id: String, readAt: Long?, locator: String? = "{}") = LibraryBook(
    stableId = id,
    title = id,
    lastReadAtEpochMillis = readAt,
    lastLocatorJson = locator
)

class SyncPushWatermarksTest {

    @Test
    fun neverPushedBookWithProgressIsPushed() {
        val watermarks = SyncPushWatermarks(MapStorage())
        val books = listOf(book("a", readAt = 100))

        assertEquals(listOf("a"), watermarks.booksToPush(SyncDestination.KOREADER, books).map { it.stableId })
    }

    @Test
    fun unchangedBookIsNotPushedAgain() {
        val watermarks = SyncPushWatermarks(MapStorage())
        watermarks.markPushed(SyncDestination.KOREADER, "a", 100)

        val result = watermarks.booksToPush(SyncDestination.KOREADER, listOf(book("a", readAt = 100)))

        assertEquals(emptyList<LibraryBook>(), result)
    }

    @Test
    fun bookReadAfterItsLastPushIsPushed() {
        val watermarks = SyncPushWatermarks(MapStorage())
        watermarks.markPushed(SyncDestination.KOREADER, "a", 100)

        val result = watermarks.booksToPush(SyncDestination.KOREADER, listOf(book("a", readAt = 101)))

        assertEquals(listOf("a"), result.map { it.stableId })
    }

    @Test
    fun booksWithoutPositionOrReadTimeAreSkipped() {
        val watermarks = SyncPushWatermarks(MapStorage())
        val books = listOf(book("noTime", readAt = null), book("noLocator", readAt = 5, locator = null))

        assertEquals(emptyList<LibraryBook>(), watermarks.booksToPush(SyncDestination.HARDCOVER, books))
    }

    @Test
    fun destinationsAreTrackedIndependently() {
        val watermarks = SyncPushWatermarks(MapStorage())
        watermarks.markPushed(SyncDestination.KOREADER, "a", 100)

        val books = listOf(book("a", readAt = 100))

        assertEquals(0, watermarks.booksToPush(SyncDestination.KOREADER, books).size)
        assertEquals(1, watermarks.booksToPush(SyncDestination.HARDCOVER, books).size)
    }

    @Test
    fun bookFinishedInTheLibraryIsSentToHardcoverOnce() {
        val watermarks = SyncPushWatermarks(MapStorage())
        watermarks.markPushed(SyncDestination.KOREADER, "a", 100)
        watermarks.markPushed(SyncDestination.HARDCOVER, "a", 100)
        val finished = book("a", readAt = 100).copy(readingStatus = ReadingStatus.FINISHED)

        watermarks.markFinishedInLibrary("a", 200)

        assertEquals(listOf(finished), watermarks.booksToPush(SyncDestination.HARDCOVER, listOf(finished)))
        assertEquals(0, watermarks.booksToPush(SyncDestination.KOREADER, listOf(finished)).size)

        watermarks.markPushed(
            SyncDestination.HARDCOVER, "a", watermarks.changedAt(SyncDestination.HARDCOVER, finished)!!
        )
        assertEquals(0, watermarks.booksToPush(SyncDestination.HARDCOVER, listOf(finished)).size)
    }

    @Test
    fun neverOpenedBookFinishedInTheLibraryIsSentToHardcover() {
        val watermarks = SyncPushWatermarks(MapStorage())
        val finished = book("a", readAt = null, locator = null).copy(readingStatus = ReadingStatus.FINISHED)

        watermarks.markFinishedInLibrary("a", 200)

        assertEquals(listOf(finished), watermarks.booksToPush(SyncDestination.HARDCOVER, listOf(finished)))
    }

    @Test
    fun finishedMarkIsIgnoredOnceTheStatusIsChangedBack() {
        val watermarks = SyncPushWatermarks(MapStorage())
        watermarks.markFinishedInLibrary("a", 200)
        val unread = book("a", readAt = null, locator = null)

        assertEquals(0, watermarks.booksToPush(SyncDestination.HARDCOVER, listOf(unread)).size)
    }

    @Test
    fun watermarkNeverMovesBackwards() {
        val storage = MapStorage()
        val watermarks = SyncPushWatermarks(storage)
        watermarks.markPushed(SyncDestination.KOREADER, "a", 200)
        watermarks.markPushed(SyncDestination.KOREADER, "a", 150)

        assertEquals(200L, storage.values["koreader:a"])
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncDeviceIdTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE).also {
        it.edit().clear().commit()
    }

    @Test
    fun readerIdWinsWhenBothExist() {
        val primary = prefs("primary").apply { edit().putString("sync_device_id", "reader").commit() }
        val legacy = prefs("legacy").apply { edit().putString("sync_device_id", "worker").commit() }

        assertEquals("reader", SyncDeviceId.resolve(primary, legacy) { "new" })
    }

    @Test
    fun workerIdIsAdoptedWhenReaderHasNone() {
        val primary = prefs("primary")
        val legacy = prefs("legacy").apply { edit().putString("sync_device_id", "worker").commit() }

        assertEquals("worker", SyncDeviceId.resolve(primary, legacy) { "new" })
        assertEquals("worker", primary.getString("sync_device_id", null))
    }

    @Test
    fun newIdIsGeneratedOnceAndReused() {
        val primary = prefs("primary")
        val legacy = prefs("legacy")

        val first = SyncDeviceId.resolve(primary, legacy) { "generated" }
        val second = SyncDeviceId.resolve(primary, legacy) { "other" }

        assertEquals("generated", first)
        assertEquals("generated", second)
    }
}
