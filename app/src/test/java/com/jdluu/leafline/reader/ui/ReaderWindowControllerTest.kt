package com.jdluu.leafline.reader.ui

import android.app.Activity
import android.graphics.Color
import com.jdluu.leafline.reader.theme.ReaderTheme
import com.jdluu.leafline.reader.theme.backgroundColor
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ReaderWindowControllerTest {

    @Test
    @Config(sdk = [34])
    fun throughAndroid14TheSystemBarsTakeThePageColour() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        @Suppress("DEPRECATION")
        activity.window.navigationBarColor = Color.BLACK

        ReaderWindowController(activity).applyThemeBackground(ReaderTheme.SEPIA, animate = false)

        val page = ReaderTheme.SEPIA.backgroundColor()
        @Suppress("DEPRECATION")
        assertEquals("dark icons need a light bar behind them", page, activity.window.navigationBarColor)
        @Suppress("DEPRECATION")
        assertEquals(page, activity.window.statusBarColor)
    }

    @Test
    @Config(sdk = [34])
    fun aDarkPageGivesDarkBars() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        // The dark page is black, so start from a light bar to see it change.
        @Suppress("DEPRECATION")
        activity.window.navigationBarColor = Color.WHITE

        ReaderWindowController(activity).applyThemeBackground(ReaderTheme.DARK, animate = false)

        @Suppress("DEPRECATION")
        assertEquals(ReaderTheme.DARK.backgroundColor(), activity.window.navigationBarColor)
    }

    @Test
    @Config(sdk = [35])
    fun fromAndroid15TheBarColourIsLeftAlone() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        @Suppress("DEPRECATION")
        val before = activity.window.navigationBarColor

        ReaderWindowController(activity).applyThemeBackground(ReaderTheme.SEPIA, animate = false)

        @Suppress("DEPRECATION")
        assertEquals(before, activity.window.navigationBarColor)
    }
}
