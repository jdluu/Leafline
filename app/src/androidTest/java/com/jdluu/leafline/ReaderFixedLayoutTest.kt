package com.jdluu.leafline

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
 * A fixed-layout book keeps its publisher's pages, so the settings sheet must not offer
 * type, spacing, or layout controls that cannot change them. The fixture is a four-page
 * `rendition:layout pre-paginated` EPUB.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class ReaderFixedLayoutTest {

    private lateinit var uiDevice: UiDevice
    private lateinit var epub: File

    @Before
    fun setUp() {
        uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        if (!uiDevice.isScreenOn) uiDevice.wakeUp()
        uiDevice.executeShellCommand("wm dismiss-keyguard")

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        epub = File(context.filesDir, "reader-fixed-layout-test.epub")
        InstrumentationRegistry.getInstrumentation().context.assets.open("fixed-layout.epub").use { input ->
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
    fun settings_forAFixedLayoutBook_offerOnlyWhatChangesThePage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.startActivity(
            ReaderActivity.newIntent(context, epub.absolutePath, showToolbar = true)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        assertNotNull(
            "Reader navigator WebView should mount",
            uiDevice.wait(Until.findObject(By.clazz(Pattern.compile(".*WebView.*"))), 20000L)
        )

        val settings = uiDevice.wait(Until.findObject(By.desc("Reader settings")), 10000L)
        assertNotNull("Toolbar should offer Reader settings", settings)
        settings.click()
        assertTrue("Settings sheet should open",
            uiDevice.wait(Until.hasObject(By.textContains("fixed layout")), 5000L))

        assertNotNull("Theme still applies", uiDevice.findObject(By.text("Theme")))
        assertNotNull("Controls still apply", uiDevice.findObject(By.text("Controls")))
        assertNull("Layout settings cannot change a fixed page", uiDevice.findObject(By.text("Layout")))
        assertNull("Text size cannot change a fixed page", uiDevice.findObject(By.text("Text size")))
        assertNull("A fixed page has no text settings to keep per book", uiDevice.findObject(By.text("This book only")))
    }
}
