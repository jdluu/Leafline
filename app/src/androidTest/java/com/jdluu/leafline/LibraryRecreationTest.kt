package com.jdluu.leafline

import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rotation, a theme change, or a text-size change recreates MainActivity. An open dialog
 * and the name typed into it must still be there afterwards.
 */
@RunWith(AndroidJUnit4::class)
class LibraryRecreationTest {

    private lateinit var uiDevice: UiDevice
    private val timeout = ReaderTestHelper.DEFAULT_TIMEOUT_MILLIS

    @Before
    fun setUp() {
        uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        ReaderTestHelper.prepareDevice(uiDevice)
    }

    @Test
    fun recreatingLibrary_keepsNewCollectionDialogAndTypedName() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            clickWhenShown(By.desc("More options"))
            clickWhenShown(By.text("Collections"))
            clickWhenShown(By.text("New"))

            val field = checkNotNull(uiDevice.wait(Until.findObject(By.clazz("android.widget.EditText")), timeout)) {
                "New collection dialog should show a name field"
            }
            field.text = TYPED_NAME
            assertTrue(uiDevice.wait(Until.hasObject(By.text(TYPED_NAME)), timeout))

            scenario.recreate()

            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            assertTrue(
                "The dialog should come back after recreation",
                uiDevice.wait(Until.hasObject(By.text("New collection")), timeout)
            )
            assertTrue(
                "The typed name should survive recreation",
                uiDevice.wait(Until.hasObject(By.text(TYPED_NAME)), timeout)
            )
            clickWhenShown(By.text("Cancel"))
        }
    }

    private fun clickWhenShown(selector: androidx.test.uiautomator.BySelector) {
        checkNotNull(uiDevice.wait(Until.findObject(selector), timeout)) { "Expected $selector" }.click()
        uiDevice.waitForIdle()
    }

    private companion object {
        const val TYPED_NAME = "Rotation keeps this"
    }
}
