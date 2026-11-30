package com.jdluu.leafline

import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
 * The reader must survive activity recreation (rotation, theme or font-scale change).
 * The fragment manager restores the Readium navigator fragment before the publication
 * is reopened, which crashed the reader until a placeholder factory was installed.
 */
@RunWith(AndroidJUnit4::class)
class ReaderRecreationTest {

    private lateinit var uiDevice: UiDevice
    private var file: File? = null

    @Before
    fun setUp() {
        uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        ReaderTestHelper.prepareDevice(uiDevice)
    }

    @After
    fun tearDown() {
        ReaderTestHelper.cleanupFile(file)
    }

    @Test
    fun recreatingReader_keepsNavigatorAndDoesNotCrash() {
        val epub = ReaderTestHelper.copyAssetToPrivateStorage("test-book.epub", "test-recreate.epub")
        file = epub
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch<ReaderActivity>(ReaderActivity.newIntent(context, epub.absolutePath)).use { scenario ->
            assertTrue(
                "Navigator WebView should mount before recreation",
                uiDevice.wait(Until.hasObject(By.clazz(Pattern.compile(".*WebView.*"))), ReaderTestHelper.DEFAULT_TIMEOUT_MILLIS)
            )

            scenario.recreate()

            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            assertTrue(
                "Navigator WebView should mount again after recreation",
                uiDevice.wait(Until.hasObject(By.clazz(Pattern.compile(".*WebView.*"))), ReaderTestHelper.DEFAULT_TIMEOUT_MILLIS)
            )
        }
    }
}
