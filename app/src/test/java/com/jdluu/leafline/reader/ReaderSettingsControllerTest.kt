package com.jdluu.leafline.reader

import app.cash.turbine.test
import com.jdluu.leafline.library.data.BookTextSettings
import com.jdluu.leafline.reader.theme.ReaderTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.shared.ExperimentalReadiumApi

/**
 * Plain JVM coverage of [ReaderSettingsController]: it owns the settings
 * state flow and fixes the submission and persistence order, while the
 * navigator, window, and storage calls are injected callbacks recorded here.
 */
@OptIn(ExperimentalReadiumApi::class)
class ReaderSettingsControllerTest {

    private class Harness(initial: ReaderSettings = ReaderSettings()) {
        val ordering = mutableListOf<String>()
        val submitted = mutableListOf<ReaderSettings>()
        val windowBrightness = mutableListOf<Float?>()
        val keepScreenOnValues = mutableListOf<Boolean>()
        val orientationValues = mutableListOf<ReaderOrientation>()
        val themeBackgroundValues = mutableListOf<ReaderTheme?>()
        val persisted = mutableListOf<ReaderSettings>()
        val bookText = mutableListOf<BookTextSettings?>()
        val controller = ReaderSettingsController(
            initialSettings = initial,
            submitToNavigator = { submitted += it; ordering += "navigator" },
            applyWindowBrightness = { windowBrightness += it; ordering += "window" },
            applyKeepScreenOn = { keepScreenOnValues += it; ordering += "keepScreenOn" },
            applyOrientation = { orientationValues += it; ordering += "orientation" },
            applyThemeBackground = { themeBackgroundValues += it; ordering += "themeBackground" },
            save = { persisted += it; ordering += "save" },
            saveBookText = { bookText += it; ordering += "bookText" }
        )
    }

    @Test
    fun `initial settings are exposed by the state flow`() {
        val harness = Harness(initial = ReaderSettings(brightness = 0.42f))

        assertEquals(0.42f, harness.controller.settings.value.brightness!!)
    }

    @Test
    fun `submit updates state, submits to navigator, applies display policies, then persists the same settings`() {
        val harness = Harness()
        val target = ReaderSettings(
            theme = ReaderTheme.DARK,
            keepScreenOn = false,
            orientation = ReaderOrientation.LANDSCAPE
        )

        harness.controller.submit(target)

        assertEquals(target, harness.controller.settings.value)
        assertEquals(listOf("navigator", "keepScreenOn", "orientation", "themeBackground", "save"), harness.ordering)
        assertEquals(listOf(target), harness.submitted)
        assertEquals(listOf(false), harness.keepScreenOnValues)
        assertEquals(listOf(ReaderOrientation.LANDSCAPE), harness.orientationValues)
        assertEquals(listOf(ReaderTheme.DARK), harness.themeBackgroundValues)
        assertEquals(listOf(target), harness.persisted)
    }

    @Test
    fun `submitBrightness clamps out of range values before applying`() = runTest {
        val harness = Harness()
        harness.controller.settings.test {
            assertEquals(ReaderSettings(), awaitItem())

            harness.controller.submitBrightness(7f)

            assertEquals(BRIGHTNESS_MAX, awaitItem().brightness!!)
        }

        assertEquals(listOf(BRIGHTNESS_MAX), harness.windowBrightness)
        assertEquals(BRIGHTNESS_MAX, harness.persisted.single().brightness!!)
    }

    @Test
    fun `submitBrightness lifts values below the floor to brightness minimum`() {
        val harness = Harness(initial = ReaderSettings(brightness = 0.5f))

        harness.controller.submitBrightness(0f)

        assertEquals(BRIGHTNESS_MIN, harness.controller.settings.value.brightness!!)
        assertEquals(listOf(BRIGHTNESS_MIN), harness.windowBrightness)
        assertEquals(BRIGHTNESS_MIN, harness.persisted.single().brightness!!)
    }

    @Test
    fun `submitBrightness null restores the system default`() {
        val harness = Harness(initial = ReaderSettings(brightness = 0.5f))

        harness.controller.submitBrightness(null)

        assertNull(harness.controller.settings.value.brightness)
        assertEquals(listOf(null as Float?), harness.windowBrightness)
        assertNull(harness.persisted.single().brightness)
    }

    @Test
    fun `brightness transitions flow state, then window, then save`() {
        val harness = Harness()

        harness.controller.submitBrightness(0.42f)

        assertEquals(listOf("window", "save"), harness.ordering)
        assertEquals(listOf(0.42f), harness.windowBrightness)
        assertEquals(0.42f, harness.persisted.single().brightness!!)
    }



    @Test
    fun `a book with its own text settings opens with them and saves nothing`() {
        val harness = Harness(initial = ReaderSettings(epub = EpubPreferences(fontSize = 1.0)))

        harness.controller.useBookText(BookTextSettings(fontSize = 1.6))

        assertTrue(harness.controller.bookTextActive.value)
        assertEquals(1.6, harness.controller.settings.value.epub.fontSize!!, 0.0)
        assertEquals(1.6, harness.submitted.single().epub.fontSize!!, 0.0)
        assertTrue(harness.persisted.isEmpty())
        assertTrue(harness.bookText.isEmpty())
    }

    @Test
    fun `a book without its own settings keeps the shared ones`() {
        val harness = Harness()

        harness.controller.useBookText(null)

        assertFalse(harness.controller.bookTextActive.value)
        assertTrue(harness.submitted.isEmpty())
    }

    @Test
    fun `text changes to a book with its own settings leave the shared text alone`() {
        val shared = ReaderSettings(epub = EpubPreferences(fontSize = 1.0))
        val harness = Harness(initial = shared)
        harness.controller.useBookText(BookTextSettings(fontSize = 1.6))

        val current = harness.controller.settings.value
        harness.controller.submit(current.copy(theme = ReaderTheme.DARK, epub = current.epub.copy(fontSize = 1.8)))

        assertEquals(1.8, harness.bookText.single()!!.fontSize!!, 0.0)
        val saved = harness.persisted.single()
        assertEquals(1.0, saved.epub.fontSize!!, 0.0)
        assertEquals(ReaderTheme.DARK, saved.theme)
    }

    @Test
    fun `keeping settings for this book saves the current text for it`() {
        val harness = Harness(initial = ReaderSettings(epub = EpubPreferences(fontSize = 1.2)))

        harness.controller.setBookTextActive(true)

        assertTrue(harness.controller.bookTextActive.value)
        assertEquals(BookTextSettings(fontSize = 1.2), harness.bookText.single())
        assertTrue(harness.persisted.isEmpty())
    }

    @Test
    fun `handing the book back forgets its settings and restores the shared text`() {
        val harness = Harness(initial = ReaderSettings(epub = EpubPreferences(fontSize = 1.0)))
        harness.controller.useBookText(BookTextSettings(fontSize = 1.6))

        harness.controller.setBookTextActive(false)

        assertFalse(harness.controller.bookTextActive.value)
        assertEquals(listOf(null as BookTextSettings?), harness.bookText)
        assertEquals(1.0, harness.controller.settings.value.epub.fontSize!!, 0.0)
        assertEquals(1.0, harness.submitted.last().epub.fontSize!!, 0.0)
    }

    @Test
    fun `brightness changes while a book has its own text save the shared text`() {
        val harness = Harness(initial = ReaderSettings(epub = EpubPreferences(fontSize = 1.0)))
        harness.controller.useBookText(BookTextSettings(fontSize = 1.6))

        harness.controller.submitBrightness(0.5f)

        val saved = harness.persisted.single()
        assertEquals(1.0, saved.epub.fontSize!!, 0.0)
        assertEquals(0.5f, saved.brightness!!)
    }

    @Test
    fun `cycleMinimalHudMode cycles sequentially through all modes`() {
        val harness = Harness(initial = ReaderSettings(minimalHudMode = MinimalHudMode.CHAPTER_AND_PERCENT))

        harness.controller.cycleMinimalHudMode()
        assertEquals(MinimalHudMode.PERCENT_ONLY, harness.controller.settings.value.minimalHudMode)

        harness.controller.cycleMinimalHudMode()
        assertEquals(MinimalHudMode.TIME_REMAINING, harness.controller.settings.value.minimalHudMode)

        harness.controller.cycleMinimalHudMode()
        assertEquals(MinimalHudMode.CHAPTER_ONLY, harness.controller.settings.value.minimalHudMode)

        harness.controller.cycleMinimalHudMode()
        assertEquals(MinimalHudMode.CHAPTER_AND_PERCENT, harness.controller.settings.value.minimalHudMode)
    }

    @Test
    fun `a new read aloud speed is clamped and saved without touching the navigator`() {
        val harness = Harness()

        harness.controller.submitTtsRate(1.5f)
        harness.controller.submitTtsRate(1.5f)
        harness.controller.submitTtsRate(9f)

        assertEquals(TTS_RATE_MAX, harness.controller.settings.value.ttsRate)
        assertEquals(listOf(1.5f, TTS_RATE_MAX), harness.persisted.map { it.ttsRate })
        assertTrue(harness.submitted.isEmpty())
    }

    @Test
    fun `a speed that is not a number reads as normal speed`() {
        assertEquals(1.0f, clampTtsRate(Float.NaN))
        assertEquals(TTS_RATE_MIN, clampTtsRate(0.1f))
    }
}
