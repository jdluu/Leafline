package com.jdluu.leafline.baselineprofile

import android.os.ParcelFileDescriptor
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code Leafline runs when it starts and when someone reads, so release builds
 * compile it ahead of time. Run on a connected phone with
 * `./gradlew :app:generateBaselineProfile`; the result is written into `app/src/main`.
 *
 * The book comes from this module's assets and goes in through the system file picker,
 * the same way a reader adds one.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        waitForLibrary(device)
    }

    @Test
    fun readingAndBrowsing() = rule.collect(packageName = PACKAGE) {
        pressHome()
        startActivityAndWait()
        waitForLibrary(device)
        if (!device.hasObject(By.textContains(BOOK_TITLE))) importProfileBook(device)

        // Open the book, turn pages both ways, look at the contents and the settings, and go back.
        device.wait(Until.findObject(By.textContains(BOOK_TITLE)), TIMEOUT)?.click()
        device.wait(Until.hasObject(By.clazz("android.webkit.WebView")), TIMEOUT)
        device.waitForIdle()
        repeat(4) { turnPage(device, forward = true) }
        repeat(2) { turnPage(device, forward = false) }
        device.click(device.displayWidth / 2, device.displayHeight / 2)
        device.wait(Until.findObject(By.desc("Contents")), TIMEOUT)?.click()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
        // The settings sheet, opened from the controls, which closing the contents may leave up.
        if (!device.hasObject(By.desc(READER_SETTINGS))) device.click(device.displayWidth / 2, device.displayHeight / 2)
        device.wait(Until.findObject(By.desc(READER_SETTINGS)), TIMEOUT)?.click()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
        device.pressBack()
        waitForLibrary(device)

        // The other tabs and back.
        for (tab in listOf("Explore", "Settings", "Library")) {
            device.wait(Until.findObject(By.text(tab)), TIMEOUT)?.click()
            device.waitForIdle()
        }
        device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 1f)
        device.waitForIdle()
    }

    /** The library is up: its import button shows as an icon, or as a labelled button when empty. */
    private fun waitForLibrary(device: UiDevice) {
        device.wait(Until.hasObject(By.desc(IMPORT)), TIMEOUT) || device.wait(Until.hasObject(By.text(IMPORT)), TIMEOUT)
    }

    private fun turnPage(device: UiDevice, forward: Boolean) {
        val y = device.displayHeight / 2
        val left = device.displayWidth / 10
        val right = device.displayWidth - left
        if (forward) device.swipe(right, y, left, y, SWIPE_STEPS) else device.swipe(left, y, right, y, SWIPE_STEPS)
        device.waitForIdle()
    }

    /** Puts the sample book in Downloads and adds it through the picker. */
    private fun importProfileBook(device: UiDevice) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val (output, input) = instrumentation.uiAutomation.executeShellCommandRw("tee $DOWNLOAD_PATH")
        ParcelFileDescriptor.AutoCloseOutputStream(input).use { sink ->
            instrumentation.context.assets.open(ASSET).use { it.copyTo(sink) }
        }
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
        // The picker lists what the media store knows about, so index the new file first.
        shell("content call --uri content://media --method scan_volume --arg external_primary")

        (device.findObject(By.desc(IMPORT)) ?: device.findObject(By.text(IMPORT))).click()
        device.wait(Until.hasObject(By.pkg(PICKER)), TIMEOUT)
        // The newest file usually heads the picker's recent list; search for it otherwise.
        val file = device.wait(Until.findObject(By.textStartsWith(FILE_NAME)), SHORT_TIMEOUT)
            ?: searchPicker(device)
        checkNotNull(file) { "The picker did not show $FILE_NAME" }.click()
        device.wait(Until.hasObject(By.textContains(BOOK_TITLE)), TIMEOUT)
    }

    /** Opens the picker's search, which is a bar on some Android versions and an icon on others. */
    private fun searchPicker(device: UiDevice): UiObject2? {
        (device.findObject(By.text("Search this device"))
            ?: device.findObject(By.res(PICKER, "option_menu_search"))
            ?: device.findObject(By.desc("Search")))?.click()
        val search = device.wait(Until.findObject(By.res(PICKER, "search_src_text")), TIMEOUT) ?: return null
        search.text = FILE_NAME.removeSuffix(".epub")
        device.pressEnter()
        return device.wait(Until.findObject(By.textStartsWith(FILE_NAME)), TIMEOUT)
    }

    private fun shell(command: String) {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    private companion object {
        const val PACKAGE = "com.jdluu.leafline"
        const val IMPORT = "Import EPUB"
        const val READER_SETTINGS = "Reader settings"
        const val PICKER = "com.android.documentsui"
        const val ASSET = "profile-book.epub"
        const val FILE_NAME = "leafline-profile-book.epub"
        const val DOWNLOAD_PATH = "/sdcard/Download/$FILE_NAME"
        const val BOOK_TITLE = "Profile Book"
        const val TIMEOUT = 10_000L
        const val SHORT_TIMEOUT = 3_000L
        const val SWIPE_STEPS = 10
    }
}
