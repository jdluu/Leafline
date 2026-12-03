package com.jdluu.leafline.reader

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.jdluu.leafline.reader.theme.ReaderTheme
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.shared.ExperimentalReadiumApi

@OptIn(ExperimentalReadiumApi::class)
@RunWith(RobolectricTestRunner::class)
class ReaderPreferencesStoreTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `load returns empty preferences when nothing saved`() {
        val store = ReaderPreferencesStore.fromContext(context)

        val loaded = store.load()

        assertNull(loaded.theme)
        assertNull(loaded.epub.fontFamily)
        assertNull(loaded.epub.lineHeight)
        assertNull(loaded.epub.pageMargins)
        assertNull(loaded.epub.publisherStyles)
        assertNull(loaded.epub.scroll)
        assertNull(loaded.epub.hyphens)
        assertNull(loaded.epub.columnCount)
        assertEquals(TapZoneConfig.DEFAULT, loaded.tapZoneConfig)
        assertEquals(PageTurnAnimation.SLIDE, loaded.pageTurnAnimation)
        assertNull(loaded.brightness)
        assertNull(loaded.preSepiaTheme)
        assertEquals(true, loaded.previewFootnotes)
        assertEquals(true, loaded.keepScreenOn)
        assertEquals(ReaderOrientation.AUTO, loaded.orientation)
        assertEquals(true, loaded.showMinimalHud)
        assertEquals(MinimalHudMode.CHAPTER_AND_PERCENT, loaded.minimalHudMode)
        assertEquals(false, loaded.hapticFeedback)
        assertEquals(true, loaded.volumeKeyNavigation)
        assertEquals(false, loaded.invertVolumeKeys)
        assertEquals(false, loaded.fullScreen)
        assertEquals(TapZoneLayout.SYMMETRIC, loaded.tapZoneConfig.layout)
    }

    @Test
    fun `save then load round trips every managed field`() {
        val store = ReaderPreferencesStore.fromContext(context)

        store.save(
            ReaderSettings(
                epub = EpubPreferences(
                    fontFamily = FontFamily.SERIF,
                    lineHeight = 1.6,
                    pageMargins = 0.75,
                    publisherStyles = false,
                    scroll = true,
                    hyphens = false,
                    columnCount = ColumnCount.TWO
                ),
                theme = ReaderTheme.SEPIA,
                tapZoneConfig = TapZoneConfig(
                    leftZone = TapZoneAction.NEXT_PAGE,
                    centerZone = TapZoneAction.NONE,
                    rightZone = TapZoneAction.TOGGLE_MENU,
                    layout = TapZoneLayout.NARROW_EDGES
                ),
                pageTurnAnimation = PageTurnAnimation.NONE,
                brightness = 0.42f,
                preSepiaTheme = ReaderTheme.LIGHT,
                previewFootnotes = false,
                keepScreenOn = false,
                orientation = ReaderOrientation.PORTRAIT,
                showMinimalHud = false,
                minimalHudMode = MinimalHudMode.TIME_REMAINING,
                hapticFeedback = true,
                volumeKeyNavigation = false,
                invertVolumeKeys = true,
                fullScreen = true
            )
        )

        val loaded = store.load()

        assertEquals(ReaderTheme.SEPIA, loaded.theme)
        assertEquals(FontFamily.SERIF, loaded.epub.fontFamily)
        assertEquals(1.6, loaded.epub.lineHeight!!, 1e-9)
        assertEquals(0.75, loaded.epub.pageMargins!!, 1e-9)
        assertEquals(false, loaded.epub.publisherStyles)
        assertEquals(true, loaded.epub.scroll)
        assertEquals(false, loaded.epub.hyphens)
        assertEquals(ColumnCount.TWO, loaded.epub.columnCount)
        assertEquals(TapZoneAction.NEXT_PAGE, loaded.tapZoneConfig.leftZone)
        assertEquals(TapZoneAction.NONE, loaded.tapZoneConfig.centerZone)
        assertEquals(TapZoneAction.TOGGLE_MENU, loaded.tapZoneConfig.rightZone)
        assertEquals(PageTurnAnimation.NONE, loaded.pageTurnAnimation)
        assertEquals(0.42f, loaded.brightness!!)
        assertEquals(ReaderTheme.LIGHT, loaded.preSepiaTheme)
        assertEquals(false, loaded.previewFootnotes)
        assertEquals(false, loaded.keepScreenOn)
        assertEquals(ReaderOrientation.PORTRAIT, loaded.orientation)
        assertEquals(false, loaded.showMinimalHud)
        assertEquals(MinimalHudMode.TIME_REMAINING, loaded.minimalHudMode)
        assertEquals(true, loaded.hapticFeedback)
        assertEquals(TapZoneLayout.NARROW_EDGES, loaded.tapZoneConfig.layout)
        assertEquals(false, loaded.volumeKeyNavigation)
        assertEquals(true, loaded.invertVolumeKeys)
        assertEquals(true, loaded.fullScreen)
    }

    @Test
    fun `saving null clears previously stored fields`() {
        val store = ReaderPreferencesStore.fromContext(context)

        store.save(
            ReaderSettings(
                epub = EpubPreferences(
                    fontFamily = FontFamily.SANS_SERIF,
                    lineHeight = 1.4,
                    pageMargins = 1.0,
                    publisherStyles = false,
                    scroll = true
                ),
                theme = ReaderTheme.DARK,
                tapZoneConfig = TapZoneConfig.REVERSED,
                pageTurnAnimation = PageTurnAnimation.NONE,
                brightness = 0.3f
            )
        )
        store.save(ReaderSettings())

        val loaded = store.load()

        assertNull(loaded.theme)
        assertNull(loaded.epub.fontFamily)
        assertNull(loaded.epub.lineHeight)
        assertNull(loaded.epub.pageMargins)
        assertNull(loaded.epub.publisherStyles)
        assertNull(loaded.epub.scroll)
        assertEquals(TapZoneConfig.DEFAULT, loaded.tapZoneConfig)
        assertEquals(PageTurnAnimation.SLIDE, loaded.pageTurnAnimation)
        assertNull(loaded.brightness)
        assertNull(loaded.preSepiaTheme)
        assertEquals(true, loaded.previewFootnotes)
    }

    @Test
    fun `second save overwrites the first choice`() {
        val store = ReaderPreferencesStore.fromContext(context)

        store.save(
            ReaderSettings(
                epub = EpubPreferences(lineHeight = 1.0),
                theme = ReaderTheme.LIGHT,
                tapZoneConfig = TapZoneConfig.REVERSED,
                pageTurnAnimation = PageTurnAnimation.NONE
            )
        )
        store.save(
            ReaderSettings(
                epub = EpubPreferences(lineHeight = 2.0),
                theme = ReaderTheme.DARK,
                tapZoneConfig = TapZoneConfig(
                    leftZone = TapZoneAction.TOGGLE_MENU,
                    centerZone = TapZoneAction.PREVIOUS_PAGE,
                    rightZone = TapZoneAction.NONE
                ),
                pageTurnAnimation = PageTurnAnimation.SLIDE
            )
        )

        val loaded = store.load()

        assertEquals(ReaderTheme.DARK, loaded.theme)
        assertEquals(2.0, loaded.epub.lineHeight!!, 1e-9)
        assertEquals(TapZoneAction.TOGGLE_MENU, loaded.tapZoneConfig.leftZone)
        assertEquals(TapZoneAction.PREVIOUS_PAGE, loaded.tapZoneConfig.centerZone)
        assertEquals(TapZoneAction.NONE, loaded.tapZoneConfig.rightZone)
        assertEquals(PageTurnAnimation.SLIDE, loaded.pageTurnAnimation)
    }

    @Test
    fun `unknown stored per-zone actions fall back to that zone default`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putString("reader_tap_zone_left", "SPIN")
            .putString("reader_tap_zone_center", "WIGGLE")
            .putString("reader_tap_zone_right", "FLIP")
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)

        val loaded = store.load()

        assertEquals(TapZoneAction.PREVIOUS_PAGE, loaded.tapZoneConfig.leftZone)
        assertEquals(TapZoneAction.TOGGLE_MENU, loaded.tapZoneConfig.centerZone)
        assertEquals(TapZoneAction.NEXT_PAGE, loaded.tapZoneConfig.rightZone)
    }

    @Test
    fun `legacy reversed preset migrates to swapped per-zone config`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putString("reader_tap_zones", "REVERSED")
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)

        assertEquals(TapZoneConfig.REVERSED, store.load().tapZoneConfig)
    }

    @Test
    fun `legacy unknown preset migrates to conventional per-zone config`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putString("reader_tap_zones", "LEFT_HANDED")
            .putString("reader_page_turn_animation", "FADE")
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)

        val loaded = store.load()

        assertEquals(TapZoneConfig.DEFAULT, loaded.tapZoneConfig)
        assertEquals(PageTurnAnimation.SLIDE, loaded.pageTurnAnimation)
    }

    @Test
    fun `per-zone keys take precedence over the stored legacy preset`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putString("reader_tap_zones", "REVERSED")
            .putString("reader_tap_zone_left", "TOGGLE_MENU")
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)

        val loaded = store.load()

        assertEquals(TapZoneAction.TOGGLE_MENU, loaded.tapZoneConfig.leftZone)
        assertEquals(TapZoneAction.TOGGLE_MENU, loaded.tapZoneConfig.centerZone)
        assertEquals(TapZoneAction.NEXT_PAGE, loaded.tapZoneConfig.rightZone)
    }

    @Test
    fun `saving removes the superseded legacy preset key`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putString("reader_tap_zones", "REVERSED")
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)

        store.save(ReaderSettings())

        assertEquals(false, preferences.contains("reader_tap_zones"))
    }

    @Test
    fun `out of range stored brightness values are clamped on load`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putFloat("reader_brightness", 7f)
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)
        assertEquals(BRIGHTNESS_MAX, store.load().brightness!!)

        preferences.edit()
            .putFloat("reader_brightness", -2f)
            .commit()
        assertEquals(BRIGHTNESS_MIN, store.load().brightness!!)
    }

    @Test
    fun `unknown stored font family falls back to original`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putString("reader_font_family", "Comic Sans")
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)

        assertNull(store.load().epub.fontFamily)
    }

    @Test
    fun `stale stored page margins snap back into range on load`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putLong(
                "reader_page_margins",
                java.lang.Double.doubleToRawLongBits(9.0)
            )
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)

        assertEquals(1.5, store.load().epub.pageMargins!!, 1e-9)

        preferences.edit()
            .putLong(
                "reader_page_margins",
                java.lang.Double.doubleToRawLongBits(0.6)
            )
            .commit()

        assertEquals(0.5, store.load().epub.pageMargins!!, 1e-9)
    }

    @Test
    fun `saved page margins snap to stepper increments`() {
        val store = ReaderPreferencesStore.fromContext(context)

        store.save(
            ReaderSettings(epub = EpubPreferences(pageMargins = 0.6))
        )

        assertEquals(0.5, store.load().epub.pageMargins!!, 1e-9)
    }

    @Test
    fun `stored publisher mode drops stale custom typography on load`() {
        val store = ReaderPreferencesStore.fromContext(context)

        store.save(
            ReaderSettings(
                epub = EpubPreferences(
                    fontFamily = FontFamily.SERIF,
                    lineHeight = 1.8,
                    pageMargins = 1.25,
                    scroll = true,
                    publisherStyles = true
                ),
                theme = ReaderTheme.SEPIA
            )
        )

        val loadedSettings = store.load()
        val loaded = loadedSettings.epub

        assertEquals(true, loaded.publisherStyles)
        assertNull(loaded.fontFamily)
        assertNull(loaded.lineHeight)
        assertNull(loaded.pageMargins)
        assertEquals(ReaderTheme.SEPIA, loadedSettings.theme)
        assertEquals(true, loaded.scroll)
    }

    @Test
    fun `stored sepia restore theme of sepia falls back to unset`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putString("reader_pre_sepia_theme", "SEPIA")
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)

        assertNull(store.load().preSepiaTheme)
    }

    @Test
    fun `unknown stored sepia restore theme falls back to unset`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit()
            .putString("reader_pre_sepia_theme", "AMBER")
            .commit()
        val store = ReaderPreferencesStore.fromContext(context)

        assertNull(store.load().preSepiaTheme)
    }

    @Test
    fun `reduce motion defaults to initialReduceMotion on first load`() {
        val store = ReaderPreferencesStore.fromContext(context)
        assertTrue(store.load(initialReduceMotion = true).reduceMotion)
    }

    @Test
    fun `stored reduce motion overrides initialReduceMotion`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit().putBoolean("reader_reduce_motion", true).commit()
        val store = ReaderPreferencesStore.fromContext(context)
        assertTrue(store.load(initialReduceMotion = false).reduceMotion)
    }

    @Test
    fun `stored reduce motion false is returned even when initial is true`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit().putBoolean("reader_reduce_motion", false).commit()
        val store = ReaderPreferencesStore.fromContext(context)
        assertFalse(store.load(initialReduceMotion = true).reduceMotion)
    }

    @Test
    fun `save and reload reduce motion round-trips`() {
        val store = ReaderPreferencesStore.fromContext(context)
        store.save(ReaderSettings(reduceMotion = true))
        assertTrue(store.load().reduceMotion)
        store.save(ReaderSettings(reduceMotion = false))
        assertFalse(store.load().reduceMotion)
    }

    @Test
    fun `save and reload hyphens true and false round-trips`() {
        val store = ReaderPreferencesStore.fromContext(context)
        store.save(ReaderSettings(epub = EpubPreferences(hyphens = true)))
        assertEquals(true, store.load().epub.hyphens)

        store.save(ReaderSettings(epub = EpubPreferences(hyphens = false)))
        assertEquals(false, store.load().epub.hyphens)
    }

    @Test
    fun `save and reload column count round-trips`() {
        val store = ReaderPreferencesStore.fromContext(context)
        store.save(ReaderSettings(epub = EpubPreferences(columnCount = ColumnCount.ONE)))
        assertEquals(ColumnCount.ONE, store.load().epub.columnCount)

        store.save(ReaderSettings(epub = EpubPreferences(columnCount = ColumnCount.AUTO)))
        assertEquals(ColumnCount.AUTO, store.load().epub.columnCount)
    }

    @Test
    fun `corrupt stored column count falls back to null`() {
        val preferences =
            context.getSharedPreferences(ReaderPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
        preferences.edit().putString("reader_column_count", "INVALID_COLUMNS").commit()
        val store = ReaderPreferencesStore.fromContext(context)
        assertNull(store.load().epub.columnCount)
    }
}
