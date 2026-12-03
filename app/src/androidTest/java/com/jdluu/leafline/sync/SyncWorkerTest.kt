package com.jdluu.leafline.sync

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.jdluu.leafline.FileHashUtil
import com.jdluu.leafline.ReaderTestHelper
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.library.LibraryBook
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The background job, run by the real WorkManager against a server on this device. */
@RunWith(AndroidJUnit4::class)
class SyncWorkerTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = context.appContainer.libraryRepository
    private lateinit var epub: File
    private lateinit var book: LibraryBook
    private var savedConfig: KoreaderSyncConfig? = null

    @Before
    fun setUp() {
        // Restored first, so the job does not replace the config below with the saved one.
        context.appContainer.restoreSyncConfig()
        savedConfig = KoreaderSyncConfigStore.config
        epub = ReaderTestHelper.copyAssetToPrivateStorage("test-book.epub", "test-sync-worker.epub")
        book = LibraryBook(
            stableId = "hash:sync-worker-test",
            title = "Worker Test",
            filePath = epub.absolutePath,
            fileHash = "sync-worker-test",
            lastReadAtEpochMillis = READ_AT,
            lastLocatorJson = """{"href":"OEBPS/ch2.xhtml","type":"application/xhtml+xml","locations":{"totalProgression":0.625}}"""
        )
        runBlocking { repository.addBook(book) }
    }

    @After
    fun tearDown() {
        KoreaderSyncConfigStore.config = savedConfig
        runBlocking { repository.deleteBook(book.stableId) }
        ReaderTestHelper.cleanupFile(epub)
        context.getSharedPreferences("sync_push_watermarks", 0).edit()
            .remove("koreader:${book.stableId}").commit()
    }

    @Test
    fun aClosedBookIsSentOnceWithTheTimeItWasRead() {
        FakeKoreaderServer().use { server ->
            KoreaderSyncConfigStore.config = KoreaderSyncConfig(server.url, "reader", "secret", enabled = true)
            val hash = FileHashUtil.koreaderHash(epub)

            runJob()
            runJob()

            val sent = server.received.filter { it["document"].asString == hash }
            assertEquals("The unchanged book must not be sent again", 1, sent.size)
            assertEquals("/body/DocFragment[2].0", sent.single()["progress"].asString)
            assertEquals(0.625, sent.single()["percentage"].asDouble, 0.0)
            assertEquals(READ_AT / 1000, sent.single()["timestamp"].asLong)
        }
    }

    private fun runJob() {
        val workManager = WorkManager.getInstance(context)
        val request = OneTimeWorkRequestBuilder<SyncWorker>().build()
        workManager.enqueue(request)
        assertTrue(
            "The job should succeed",
            ReaderTestHelper.waitUntil(20000L) {
                workManager.getWorkInfoById(request.id).get()?.state == WorkInfo.State.SUCCEEDED
            }
        )
    }

    private companion object {
        const val READ_AT = 1_700_000_000_000L
    }
}
