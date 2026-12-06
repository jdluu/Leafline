package com.jdluu.leafline

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
 * Some EPUBs list the same contents entry twice. The contents list is keyed by entry,
 * and it is built as soon as a book opens, so a repeated key once crashed the reader
 * before the first page. The fixture's contents read "Chapter 1", "Chapter 1", "Chapter 2".
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class ReaderRepeatedContentsTest {

    private lateinit var uiDevice: UiDevice
    private lateinit var epub: File

    @Before
    fun setUp() {
        uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        if (!uiDevice.isScreenOn) uiDevice.wakeUp()
        uiDevice.executeShellCommand("wm dismiss-keyguard")

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        epub = File(context.filesDir, "reader-repeated-contents-test.epub")
        InstrumentationRegistry.getInstrumentation().context.assets.open("repeated-contents-entry.epub").use { input ->
            epub.outputStream().use { output -> input.copyTo(output) }
        }
    }

    @After
    fun tearDown() {
        epub.delete()
        uiDevice.pressBack()
        uiDevice.pressBack()
    }

    @Test
    fun aBookListingOneChapterTwice_opensAndShowsEveryEntry() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.startActivity(
            ReaderActivity.newIntent(context, epub.absolutePath, showToolbar = true)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        assertNotNull(
            "Reader navigator WebView should mount",
            uiDevice.wait(Until.findObject(By.clazz(Pattern.compile(".*WebView.*"))), 20000L)
        )

        val contents = uiDevice.wait(Until.findObject(By.desc("Contents")), 10000L)
        assertNotNull("Toolbar should offer Contents", contents)
        contents.click()
        assertNotNull("Contents should list Chapter 2",
            uiDevice.wait(Until.findObject(By.text("Chapter 2")), 5000L))
        // At least two: some WebViews expose the page's own "Chapter 1" heading as well.
        assertTrue("Both Chapter 1 entries should be listed", uiDevice.findObjects(By.text("Chapter 1")).size >= 2)
    }
}
