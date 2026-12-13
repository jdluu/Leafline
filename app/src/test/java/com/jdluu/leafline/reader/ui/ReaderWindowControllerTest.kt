package com.jdluu.leafline.reader.ui

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import com.jdluu.leafline.R
import com.jdluu.leafline.reader.theme.ReaderTheme
import com.jdluu.leafline.reader.theme.backgroundColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    @Config(sdk = [28])
    fun throughAndroid10TheInsetsStopBeforeThePages() {
        assertFalse("a page saw the insets", pageSeesInsets())
    }

    @Test
    @Config(sdk = [34])
    fun fromAndroid11ThePagesStillGetTheInsets() {
        assertTrue("a page missed the insets", pageSeesInsets())
    }

    /** Lays out the reader's page container with one page in it, and sends the window's insets down. */
    private fun pageSeesInsets(): Boolean {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        val container = FragmentContainerView(activity).apply { id = R.id.navigator_container }
        activity.setContentView(container)
        val page = PageFragment()
        activity.supportFragmentManager.beginTransaction().add(R.id.navigator_container, page).commitNow()

        ReaderWindowController(activity).keepInsetsFromPages()
        // The window's own insets, since built ones arrive already consumed before Android 10.
        @Suppress("DEPRECATION")
        val insets = activity.window.decorView.rootWindowInsets.replaceSystemWindowInsets(0, 63, 0, 0)
        container.dispatchApplyWindowInsets(insets)
        return page.sawInsets
    }

    class PageFragment : Fragment() {
        var sawInsets = false

        override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
            View(inflater.context).apply {
                setOnApplyWindowInsetsListener { _, insets -> sawInsets = true; insets }
            }
    }
}
