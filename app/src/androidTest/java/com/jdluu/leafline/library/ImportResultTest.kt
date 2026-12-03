package com.jdluu.leafline.library

import android.app.Activity
import android.app.Instrumentation
import android.content.ClipData
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.jdluu.leafline.MainActivity
import com.jdluu.leafline.ReaderTestHelper
import com.jdluu.leafline.di.appContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** What a reader is told after an import, with the system file picker answered for them. */
@RunWith(AndroidJUnit4::class)
class ImportResultTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository = context.appContainer.libraryRepository
    private val uiDevice = UiDevice.getInstance(instrumentation)
    private val picked = File(context.cacheDir, "import-result-test").apply { mkdirs() }
    private val book = File(picked, "good.epub")
    private val broken = File(picked, "broken.epub")
    private var monitor: Instrumentation.ActivityMonitor? = null
    private lateinit var before: Set<String>

    @Before
    fun setUp() {
        ReaderTestHelper.prepareDevice(uiDevice)
        instrumentation.context.assets.open("test-book.epub").use { input ->
            book.outputStream().use { input.copyTo(it) }
        }
        broken.writeText("not a book")
        before = runBlocking { ids() }
    }

    @After
    fun tearDown() {
        monitor?.let(instrumentation::removeMonitor)
        picked.deleteRecursively()
        runBlocking {
            repository.getAllBooks().first().filter { it.stableId !in before }.forEach {
                repository.deleteBook(it.stableId)
                context.appContainer.deleteOrphanedBookFile(it.filePath)
            }
        }
    }

    @Test
    fun aBrokenFileIsExplainedAndAKnownBookIsNotCountedTwice() {
        ActivityScenario.launch(MainActivity::class.java).use {
            answerPicker(book, broken)
            clickImport()
            waitFor("1 book imported, 1 file could not be imported")
            waitFor("Not an EPUB that Leafline can read")
            click(By.text("OK"))
            assertTrue(uiDevice.wait(Until.gone(By.text("Import problems")), 5000L))

            answerPicker(book)
            clickImport()
            waitFor("1 book already in your library")
        }
    }

    private suspend fun ids() = repository.getAllBooks().first().map { it.stableId }.toSet()

    private fun answerPicker(vararg files: File) {
        monitor?.let(instrumentation::removeMonitor)
        val clip = ClipData.newRawUri("", Uri.fromFile(files.first()))
        files.drop(1).forEach { clip.addItem(ClipData.Item(Uri.fromFile(it))) }
        val result = Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().apply { clipData = clip })
        val filter = IntentFilter(Intent.ACTION_OPEN_DOCUMENT).apply { addDataType("*/*") }
        monitor = instrumentation.addMonitor(filter, result, true)
    }

    /** A button with text in an empty library, an icon once there are books. */
    private fun clickImport() {
        val icon = uiDevice.wait(Until.findObject(By.desc("Import EPUB")), 3000L)
        if (icon != null) icon.click() else click(By.text("Import EPUB"))
    }

    private fun click(selector: BySelector) {
        val control = uiDevice.wait(Until.findObject(selector), 10000L)
        assertNotNull("Not on screen: $selector", control)
        control.click()
    }

    private fun waitFor(text: String) =
        assertTrue("Not on screen: $text", uiDevice.wait(Until.hasObject(By.text(text)), 10000L))
}
