package com.jdluu.leafline

import android.os.Build
import android.view.View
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
    private var immersiveConfirmations = ""

    @Before
    fun setUp() {
        ReaderTestHelper.prepareDevice(uiDevice)
        // Some Android versions cover the app with a one-time "Viewing full screen"
        // prompt the first time it hides the bars, and the reader can't be driven behind it.
        immersiveConfirmations = uiDevice.executeShellCommand("settings get secure $IMMERSIVE_CONFIRMATIONS").trim()
        uiDevice.executeShellCommand("settings put secure $IMMERSIVE_CONFIRMATIONS confirmed")
        before = preferences.load()
        book = ReaderTestHelper.copyAssetToPrivateStorage("test-book.epub", "full-screen-test.epub")
    }

    @After
    fun tearDown() {
        preferences.save(before)
        if (immersiveConfirmations.isEmpty() || immersiveConfirmations == "null") {
            uiDevice.executeShellCommand("settings delete secure $IMMERSIVE_CONFIRMATIONS")
        } else {
            uiDevice.executeShellCommand("settings put secure $IMMERSIVE_CONFIRMATIONS $immersiveConfirmations")
        }
        ReaderTestHelper.cleanupFile(book)
    }

    @Test
    fun barsFollowTheControlsAndTheTextStaysPut() {
        preferences.save(before.copy(fullScreen = true))
        ActivityScenario.launch<ReaderActivity>(ReaderActivity.newIntent(context, book.absolutePath)).use { reader ->
            waitForText(reader)
            assertBars(reader, visible = false)
            val hidden = textBounds(reader)

            uiDevice.click(uiDevice.displayWidth / 2, uiDevice.displayHeight / 2)
            assertTrue(uiDevice.wait(Until.hasObject(By.desc("Reader settings")), 5000L))
            assertBars(reader, visible = true)
            assertEquals(hidden, textBounds(reader))

            uiDevice.pressBack()
            assertTrue(uiDevice.wait(Until.gone(By.desc("Reader settings")), 5000L))
            assertBars(reader, visible = false)
            assertEquals(hidden, textBounds(reader))
        }
    }

    @Test
    fun barsStayWhenFullScreenIsOff() {
        preferences.save(before.copy(fullScreen = false))
        ActivityScenario.launch<ReaderActivity>(ReaderActivity.newIntent(context, book.absolutePath)).use { reader ->
            waitForText(reader)
            assertBars(reader, visible = true)
        }
    }

    private fun waitForText(reader: ActivityScenario<ReaderActivity>) {
        val loaded = ReaderTestHelper.waitUntil(20000L) {
            ReaderTestHelper.askPage(reader, "document.body.textContent").orEmpty().contains("Chapter One")
        }
        assertTrue("The page should show Chapter One", loaded)
    }

    /**
     * Where the page's heading is settled: two equal readings in a row. The place of the page
     * on the screen, then the heading's place and size inside it.
     */
    private fun textBounds(reader: ActivityScenario<ReaderActivity>): String {
        var last = ""
        val settled = ReaderTestHelper.waitUntil(5000L) {
            var page = ""
            reader.onActivity { activity ->
                ReaderTestHelper.visibleWebView(activity.window.decorView)?.let { webView ->
                    val place = IntArray(2).also(webView::getLocationOnScreen)
                    page = "${place.joinToString()} ${webView.width}x${webView.height}"
                }
            }
            val heading = ReaderTestHelper.askPage(reader, HEADING_BOUNDS)
            val now = if (page.isEmpty() || heading == null || heading == "null") "" else "$page $heading"
            val same = now.isNotEmpty() && now == last
            last = now
            same
        }
        assertTrue("The page text did not settle: $last", settled)
        return last
    }

    private fun assertBars(reader: ActivityScenario<ReaderActivity>, visible: Boolean) {
        val reached = ReaderTestHelper.waitUntil(5000L) {
            var shown = !visible
            reader.onActivity { activity ->
                val decorView = activity.window.decorView
                shown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val insets = ViewCompat.getRootWindowInsets(decorView)
                    insets?.isVisible(WindowInsetsCompat.Type.statusBars()) ?: shown
                } else {
                    // Before Android 11 the root insets can't tell a hidden bar from a shown one.
                    @Suppress("DEPRECATION")
                    (decorView.windowSystemUiVisibility and View.SYSTEM_UI_FLAG_FULLSCREEN) == 0
                }
            }
            shown == visible
        }
        assertTrue("Status bar visible should be $visible", reached)
    }

    private companion object {
        const val IMMERSIVE_CONFIRMATIONS = "immersive_mode_confirmations"
        const val HEADING_BOUNDS = """
            (function() {
                var heading = document.querySelector('h1, h2');
                if (!heading) return null;
                var box = heading.getBoundingClientRect();
                return [box.left, box.top, box.width, box.height].join(' ');
            })();
        """
    }
}
