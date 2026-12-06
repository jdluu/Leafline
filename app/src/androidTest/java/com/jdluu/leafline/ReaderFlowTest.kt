package com.jdluu.leafline

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.library.LibraryBook
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * End-to-end reader flow tests (#28): copy a bundled EPUB to app storage,
 * open it in ReaderActivity, and exercise navigation, search, and the
 * toolbar. Uses UiDevice so it runs against the real navigator stack.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class ReaderFlowTest {

    private lateinit var uiDevice: UiDevice
    private var epubPath: String? = null

    @Before
    fun setUp() {
        uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        // The instrumentation's accessibility view of the app is empty while the
        // screen is off or a keyguard is up, which makes every findObject return
        // null (#96). Bring the device to a ready state before querying.
        if (!uiDevice.isScreenOn) {
            uiDevice.wakeUp()
        }
        uiDevice.executeShellCommand("wm dismiss-keyguard")

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Copy asset EPUB (packaged in the androidTest APK) into app-private
        // storage so ReaderActivity can open it. Use the instrumentation's own
        // context to read androidTest assets.
        val file = java.io.File(context.filesDir, "reader-flow-test.epub")
        InstrumentationRegistry.getInstrumentation().context.assets.open("test-book.epub").use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        epubPath = file.absolutePath

        // Start from a clean launch of MainActivity (ensures DB initialized).
        context.startActivity(
            android.content.Intent(context, MainActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        assertTrue(
            "Library screen should settle before opening the reader",
            waitForAny(15000L, *libraryMarkers()) != null
        )
    }

    @After
    fun tearDown() {
        epubPath?.let { path ->
            InstrumentationRegistry.getInstrumentation()
                .targetContext.getFileStreamPath(java.io.File(path).name)?.delete()
        }
        uiDevice.pressBack()
    }

    private fun waitForAny(timeoutMillis: Long, vararg selectors: BySelector): UiObject2? =
        ReaderTestHelper.waitForAny(uiDevice, timeoutMillis, *selectors)

    /**
     * Markers of the library screen regardless of data state: the top bar title
     * plus the Import EPUB affordances (labeled button when empty, FAB otherwise).
     */
    private fun libraryMarkers(): Array<BySelector> = arrayOf(
        By.text("Leafline"),
        By.text("Import EPUB"),
        By.desc("Import EPUB")
    )

    private fun launchReader(showToolbar: Boolean = false) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = ReaderActivity.newIntent(context, epubPath!!, showToolbar = showToolbar)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        // The Readium navigator renders inside a WebView; wait for it to attach
        // so a missing-content failure points at rendering, not mounting.
        assertNotNull(
            "Reader navigator WebView should mount",
            uiDevice.wait(Until.findObject(By.clazz(Pattern.compile(".*WebView.*"))), 20000L)
        )
        assertTrue("Reader should display Chapter One heading",
            uiDevice.wait(Until.hasObject(By.textContains("Chapter One")), 20000L))
    }

    @Test
    fun openBook_rendersFirstChapter() {
        launchReader()
        assertNotNull(uiDevice.findObject(By.textContains("Chapter One")))
    }

    @Test
    fun navigate_nextPageMovesTheReadingPosition() {
        launchReader()
        val status = By.descContains("Reading status")
        val before = uiDevice.wait(Until.findObject(status), 10000L)?.contentDescription
        assertNotNull("Reading status should be shown", before)

        // Turn pages forward. Asserting on the reading position rather than on
        // page text: the first chapter's text is still in the WebView after a turn,
        // so a text check passed even when the page never moved. The fixture's
        // chapters are smaller than one Readium position, so the position only moves
        // when a turn crosses into the next chapter; keep turning until it does.
        val width = uiDevice.displayWidth
        val height = uiDevice.displayHeight
        var moved = false
        repeat(MAX_PAGE_TURNS) { turn ->
            if (moved) return@repeat
            // Alternate the right-edge tap zone and a swipe: a slow emulator can miss
            // a fling, while the tap zone is the reader's own page-turn control.
            if (turn % 2 == 0) {
                uiDevice.click(width * 9 / 10, height / 2)
            } else {
                uiDevice.swipe(width * 4 / 5, height / 2, width / 5, height / 2, 40)
            }
            moved = ReaderTestHelper.waitUntil(3000L) {
                val now = uiDevice.findObject(status)?.contentDescription
                now != null && now != before
            }
        }
        assertTrue("Reading position should change after turning pages (was: $before)", moved)
    }

    private companion object {
        /** More than the fixture's first chapter needs to reach the second. */
        const val MAX_PAGE_TURNS = 8
    }

    @Test
    fun toolbar_showsTheTitleEditedInTheLibrary() {
        val repository = InstrumentationRegistry.getInstrumentation()
            .targetContext.appContainer.libraryRepository
        val book = LibraryBook(
            stableId = "hash:edited-title-test",
            title = "My Corrected Title",
            filePath = epubPath!!,
            fileHash = "edited-title-test"
        )
        runBlocking { repository.addBook(book) }
        try {
            launchReader(showToolbar = true)
            assertTrue(
                "The toolbar should be showing",
                uiDevice.wait(Until.hasObject(By.desc("Search in book")), 10000L)
            )
            assertTrue(
                "The reader should show the library's title, not the file's",
                uiDevice.wait(Until.hasObject(By.text(book.title)), 10000L)
            )
        } finally {
            runBlocking { repository.deleteBook(book.stableId) }
        }
    }

    @Test
    fun toolbar_backReturnsToLibrary() {
        launchReader()
        uiDevice.pressBack()
        uiDevice.waitForIdle()
        assertTrue("Should return to Library after back",
            waitForAny(10000L, *libraryMarkers()) != null)
    }

    @Test
    fun drawer_backClosesTheDrawerAndKeepsTheBookOpen() {
        launchReader(showToolbar = true)
        val contents = uiDevice.wait(Until.findObject(By.desc("Contents")), 10000L)
        assertNotNull("Toolbar should offer Contents", contents)
        contents.click()
        assertTrue("Drawer should open",
            uiDevice.wait(Until.hasObject(By.desc("Close navigation menu")), 5000L))

        uiDevice.pressBack()

        assertTrue("Back should close the drawer",
            uiDevice.wait(Until.gone(By.desc("Close navigation menu")), 5000L))
        assertNotNull("The book should still be open",
            uiDevice.findObject(By.clazz(Pattern.compile(".*WebView.*"))))
    }
}
