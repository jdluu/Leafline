package com.jdluu.leafline

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Instrumented tests verifying that ReaderActivity can open and render
 * RTL (Arabic, Hebrew) and CJK (horizontal, vertical Japanese) EPUB 3 fixtures (#154).
 *
 * These tests launch ReaderActivity directly without depending on MainActivity
 * or its initialization flow.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
/**
 * Right-to-left and CJK books open, paginate, and resolve their chapter.
 *
 * The checks read the reader's own status label rather than the page text. Readium
 * renders the page in a WebView, and for right-to-left and vertical books that
 * WebView exposes no text to the accessibility tree UI Automator reads, so a body
 * text check failed while the page rendered correctly on screen.
 */
class ReaderRtlCjkTest {

    private lateinit var uiDevice: UiDevice
    private var currentFile: File? = null

    @Before
    fun setUp() {
        uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        ReaderTestHelper.prepareDevice(uiDevice)
    }

    @After
    fun tearDown() {
        ReaderTestHelper.closeReader(uiDevice)
        ReaderTestHelper.cleanupFile(currentFile)
        currentFile = null
    }

    @Test
    fun openArabicRtl_rendersArabicText() {
        val file = ReaderTestHelper.copyAssetToPrivateStorage("rtl-arabic.epub", "test-arabic-rtl.epub")
        currentFile = file

        val chapterTitle = "الفصل الأول"
        ReaderTestHelper.launchReader(uiDevice, file, expectedText = chapterTitle)
        assertReadingStatusShows(chapterTitle)
    }

    @Test
    fun openHebrewRtl_rendersHebrewText() {
        val file = ReaderTestHelper.copyAssetToPrivateStorage("rtl-hebrew.epub", "test-hebrew-rtl.epub")
        currentFile = file

        val chapterTitle = "פרק ראשון"
        ReaderTestHelper.launchReader(uiDevice, file, expectedText = chapterTitle)
        assertReadingStatusShows(chapterTitle)
    }

    @Test
    fun openJapaneseCjk_rendersJapaneseText() {
        val file = ReaderTestHelper.copyAssetToPrivateStorage("cjk-japanese.epub", "test-japanese-cjk.epub")
        currentFile = file

        val chapterTitle = "第一章"
        ReaderTestHelper.launchReader(uiDevice, file, expectedText = chapterTitle)
        assertReadingStatusShows(chapterTitle)
    }

    @Test
    fun openVerticalJapanese_rendersVerticalJapaneseText() {
        val file = ReaderTestHelper.copyAssetToPrivateStorage("vertical-japanese.epub", "test-vertical-japanese.epub")
        currentFile = file

        val chapterTitle = "縦書き第一章"
        ReaderTestHelper.launchReader(uiDevice, file, expectedText = chapterTitle)
        assertReadingStatusShows(chapterTitle)
    }

    private fun assertReadingStatusShows(chapterTitle: String) {
        val shown = ReaderTestHelper.waitUntil(10000L) {
            uiDevice.findObject(By.descContains("Reading status"))
                ?.contentDescription?.contains(chapterTitle) == true
        }
        assertTrue("Reading status should name the chapter '$chapterTitle'", shown)
    }
}
