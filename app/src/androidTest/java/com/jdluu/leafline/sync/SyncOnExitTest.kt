package com.jdluu.leafline.sync

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.jdluu.leafline.ReaderActivity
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

/** Leaving the reader sends the position, although the activity is gone before the reply. */
@RunWith(AndroidJUnit4::class)
class SyncOnExitTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private lateinit var epub: File
    private lateinit var book: LibraryBook
    private var savedConfig: KoreaderSyncConfig? = null

    @Before
    fun setUp() {
        ReaderTestHelper.prepareDevice(uiDevice)
        context.appContainer.restoreSyncConfig()
        savedConfig = KoreaderSyncConfigStore.config
        epub = ReaderTestHelper.copyAssetToPrivateStorage("test-book.epub", "test-sync-exit.epub")
        book = LibraryBook(
            stableId = "hash:sync-on-exit-test",
            title = "Sync Test",
            filePath = epub.absolutePath,
            fileHash = "sync-on-exit-test"
        )
        runBlocking { context.appContainer.libraryRepository.addBook(book) }
    }

    @After
    fun tearDown() {
        KoreaderSyncConfigStore.config = savedConfig
        runBlocking { context.appContainer.libraryRepository.deleteBook(book.stableId) }
        ReaderTestHelper.cleanupFile(epub)
        context.getSharedPreferences("sync_push_watermarks", 0).edit().remove(WATERMARK).commit()
    }

    @Test
    fun closingTheReaderSendsThePositionAndRemembersIt() {
        FakeKoreaderServer(putDelayMillis = 2000).use { server ->
            KoreaderSyncConfigStore.config = KoreaderSyncConfig(server.url, "reader", "secret", enabled = true)

            ActivityScenario.launch<ReaderActivity>(ReaderActivity.newIntent(context, epub.absolutePath)).use {
                assertTrue(uiDevice.wait(Until.hasObject(By.textContains("Chapter One")), 20000L))
            }

            assertTrue("Nothing was sent", ReaderTestHelper.waitUntil(5000L) { server.received.isNotEmpty() })
            assertEquals("/body/DocFragment[1].0", server.received.first()["progress"].asString)
            assertTrue(
                "The push succeeded but was not remembered",
                ReaderTestHelper.waitUntil(6000L) {
                    context.getSharedPreferences("sync_push_watermarks", 0).contains(WATERMARK)
                }
            )
        }
    }

    private companion object {
        const val WATERMARK = "koreader:hash:sync-on-exit-test"
    }
}
