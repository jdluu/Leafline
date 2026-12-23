package com.jdluu.leafline.library

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.jdluu.leafline.MainActivity
import com.jdluu.leafline.R
import com.jdluu.leafline.ReaderTestHelper
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.hardcover.HardcoverConfig
import com.jdluu.leafline.hardcover.HardcoverConfigStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HardcoverMissingEditionTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val container = context.appContainer
    private val book = LibraryBook(
        stableId = "identifier:urn:isbn:9780000000002:hash:hardcover-missing-test",
        title = "Hardcover Lacks This",
        filePath = "/missing/hardcover-missing-test.epub",
        fileHash = "hardcover-missing-test"
    )
    private var savedConfig: HardcoverConfig? = null

    @Before
    fun setUp() {
        ReaderTestHelper.prepareDevice(uiDevice)
        savedConfig = HardcoverConfigStore.config
        runBlocking { container.libraryRepository.addBook(book) }
        container.hardcoverTracking.setEditionMissing(book.stableId, true)
    }

    @After
    fun tearDown() {
        HardcoverConfigStore.config = savedConfig
        container.hardcoverTracking.setEditionMissing(book.stableId, false)
        runBlocking { container.libraryRepository.deleteBook(book.stableId) }
    }

    @Test
    fun theDetailsSayWhenHardcoverHasNoEdition() {
        ActivityScenario.launch(MainActivity::class.java).use {
            shown(By.text(book.title))
            HardcoverConfigStore.config = HardcoverConfig(token = "test", enabled = true)
            shown(By.text(book.title)).longClick()
            shown(By.desc(context.getString(R.string.library_top_more_bulk_actions))).click()
            shown(By.text(context.getString(R.string.book_list_row_book_details))).click()
            assertTrue(
                uiDevice.wait(
                    Until.hasObject(By.text(context.getString(R.string.book_detail_hardcover_lacks_edition))),
                    TIMEOUT_MILLIS
                )
            )
        }
    }

    private fun shown(selector: BySelector): UiObject2 =
        checkNotNull(uiDevice.wait(Until.findObject(selector), TIMEOUT_MILLIS)) { "Expected $selector" }

    private companion object {
        const val TIMEOUT_MILLIS = 15000L
    }
}
