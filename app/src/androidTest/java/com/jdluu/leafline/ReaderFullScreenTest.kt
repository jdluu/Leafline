package com.jdluu.leafline

import android.graphics.Rect
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.jdluu.leafline.reader.ReaderPreferencesStore
import com.jdluu.leafline.reader.ReaderSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Full screen hides the system bars over the page, and showing them leaves the text alone. */
@RunWith(AndroidJUnit4::class)
class ReaderFullScreenTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val preferences = ReaderPreferencesStore.fromContext(context)
    private lateinit var before: ReaderSettings
    private lateinit var book: File

    @Before
    fun setUp() {
        ReaderTestHelper.prepareDevice(uiDevice)
        before = preferences.load(initialReduceMotion = false)
        book = ReaderTestHelper.copyAssetToPrivateStorage("test-book.epub", "full-screen-test.epub")
    }

    @After
    fun tearDown() {
        preferences.save(before)
        ReaderTestHelper.cleanupFile(book)
    }

    @Test
    fun barsFollowTheControlsAndTheTextStaysPut() {
        preferences.save(before.copy(fullScreen = true))
        ActivityScenario.launch<ReaderActivity>(ReaderActivity.newIntent(context, book.absolutePath)).use { reader ->
            waitForText()
            assertBars(reader, visible = false)
            val hidden = textBounds()

            uiDevice.click(uiDevice.displayWidth / 2, uiDevice.displayHeight / 2)
            assertTrue(uiDevice.wait(Until.hasObject(By.desc("Reader settings")), 5000L))
            assertBars(reader, visible = true)
            assertEquals(hidden, textBounds())

            uiDevice.pressBack()
            assertTrue(uiDevice.wait(Until.gone(By.desc("Reader settings")), 5000L))
            assertBars(reader, visible = false)
            assertEquals(hidden, textBounds())
        }
    }

    @Test
    fun barsStayWhenFullScreenIsOff() {
        preferences.save(before.copy(fullScreen = false))
        ActivityScenario.launch<ReaderActivity>(ReaderActivity.newIntent(context, book.absolutePath)).use { reader ->
            waitForText()
            assertBars(reader, visible = true)
        }
    }

    private fun waitForText() =
        assertTrue(uiDevice.wait(Until.hasObject(By.textContains("Chapter One")), 20000L))

    /**
     * The settled place of the first text on the page: two equal readings in a row. Looked up
     * inside the page, because the footer and the controls repeat the chapter title.
     */
    private fun textBounds(): Rect {
        var last = Rect()
        ReaderTestHelper.waitUntil(5000L) {
            val now = uiDevice.findObject(By.clazz("android.webkit.WebView"))
                ?.findObject(By.textContains("Chapter One").clazz("android.widget.TextView"))
                ?.visibleBounds ?: Rect()
            val settled = now == last && !now.isEmpty
            last = now
            settled
        }
        assertTrue("The page text was not found", !last.isEmpty)
        return last
    }

    private fun assertBars(reader: ActivityScenario<ReaderActivity>, visible: Boolean) {
        val reached = ReaderTestHelper.waitUntil(5000L) {
            var shown = !visible
            reader.onActivity { activity ->
                val insets = ViewCompat.getRootWindowInsets(activity.window.decorView)
                shown = insets?.isVisible(WindowInsetsCompat.Type.statusBars()) ?: shown
            }
            shown == visible
        }
        assertTrue("Status bar visible should be $visible", reached)
    }
}
