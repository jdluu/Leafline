package com.jdluu.leafline.library

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.jdluu.leafline.MainActivity
import com.jdluu.leafline.ReaderTestHelper
import com.jdluu.leafline.di.appContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Backup and restore as a reader does them, with the system file picker answered for them. */
@RunWith(AndroidJUnit4::class)
class BackupSheetTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository = context.appContainer.libraryRepository
    private val uiDevice = UiDevice.getInstance(instrumentation)
    private val backup = File(context.filesDir, "backup-sheet-test.json")
    private val monitors = mutableListOf<Instrumentation.ActivityMonitor>()

    @Before
    fun setUp() = ReaderTestHelper.prepareDevice(uiDevice)

    @After
    fun tearDown() {
        monitors.forEach(instrumentation::removeMonitor)
        backup.delete()
        runBlocking { shelves().forEach { repository.deleteCollection(it.id) } }
    }

    @Test
    fun aBackupSavedOverALongerFileRestoresADeletedCollection() {
        runBlocking { repository.createCollection(SHELF) }
        // Older and longer than the new backup, so leftovers would break the file.
        backup.writeText("x".repeat(200_000))
        answerPicker(Intent.ACTION_CREATE_DOCUMENT)
        answerPicker(Intent.ACTION_OPEN_DOCUMENT)

        ActivityScenario.launch(MainActivity::class.java).use {
            click(By.text("Settings"))
            uiDevice.wait(Until.findObject(By.scrollable(true)), 10000L)
                ?.scrollUntil(Direction.DOWN, Until.findObject(By.text("Backup & restore")))
            click(By.text("Backup & restore"))
            click(By.text("Export to file"))
            waitFor("Library backup saved successfully.")
            assertTrue("The old text is still in the file", backup.readText().trim().endsWith("}"))

            runBlocking { shelves().forEach { shelf -> repository.deleteCollection(shelf.id) } }
            click(By.text("Restore from file"))
            waitFor("Backup restored successfully.")
        }

        assertEquals(1, runBlocking { shelves().size })
    }

    private suspend fun shelves() = repository.getAllCollections().first().filter { it.name == SHELF }

    private fun answerPicker(action: String) {
        val result = Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(backup)))
        val filter = IntentFilter(action).apply { addDataType("*/*") }
        monitors += instrumentation.addMonitor(filter, result, true)
    }

    private fun click(selector: BySelector) {
        val control = uiDevice.wait(Until.findObject(selector), 10000L)
        assertNotNull("Not on screen: $selector", control)
        control.click()
    }

    private fun waitFor(message: String) {
        val shown = uiDevice.wait(Until.hasObject(By.text(message)), 10000L)
        val failure = uiDevice.findObject(By.textContains("failed:"))?.text
        assertTrue("Expected \"$message\" but saw: $failure", shown)
    }

    private companion object {
        const val SHELF = "Backup Sheet Test"
    }
}
