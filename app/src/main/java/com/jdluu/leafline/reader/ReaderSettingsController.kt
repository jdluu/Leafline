package com.jdluu.leafline.reader

import com.jdluu.leafline.library.data.BookTextSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the reader settings state and the submission and persistence order the
 * settings sheet and quick controls rely on. UI reads [settings] and drives
 * transitions through [submit], and [submitBrightness].
 *
 * The Readium navigator and window brightness calls stay behind injected
 * callbacks: mapping the pure [com.jdluu.leafline.reader.theme.ReaderTheme]
 * onto the Readium theme touches types whose static initializers need an
 * Android runtime, and the window lives on the activity. Keeping those at the
 * Android boundary leaves this class plain-JVM testable.
 */
class ReaderSettingsController(
    initialSettings: ReaderSettings,
    private val submitToNavigator: (ReaderSettings) -> Unit,
    private val applyWindowBrightness: (Float?) -> Unit,
    private val applyKeepScreenOn: (Boolean) -> Unit = {},
    private val applyOrientation: (ReaderOrientation) -> Unit = {},
    private val applyThemeBackground: (com.jdluu.leafline.reader.theme.ReaderTheme?) -> Unit = {},
    private val save: (ReaderSettings) -> Unit,
    /** Saves the open book's own text settings, or forgets them when null. */
    private val saveBookText: (BookTextSettings?) -> Unit = {},
    private val isCustomFont: (String) -> Boolean = { false }
) {

    private val _settings = MutableStateFlow(initialSettings)

    /**
     * The settings every book without its own shares. While the open book keeps its
     * own text settings, they differ from [settings] in [ReaderSettings.epub] only.
     */
    private var shared: ReaderSettings = initialSettings

    private val _bookTextActive = MutableStateFlow(false)

    /** True while the open book keeps its own text settings. */
    val bookTextActive: StateFlow<Boolean> = _bookTextActive.asStateFlow()

    /** Current reader settings, observed by the overlay UI. */
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    /**
     * Applies [settings] as the current reader settings: updates state, hands
     * them to the navigator, applies display/window policies, then persists them.
     */
    fun submit(settings: ReaderSettings) {
        val previousTheme = _settings.value.theme
        _settings.value = settings
        submitToNavigator(settings)
        applyKeepScreenOn(settings.keepScreenOn)
        applyOrientation(settings.orientation)
        if (previousTheme != settings.theme) {
            applyThemeBackground(settings.theme)
        }
        if (_bookTextActive.value) {
            saveBookText(settings.epub.toBookTextSettings())
            shared = settings.copy(epub = shared.epub)
        } else {
            shared = settings
        }
        save(shared)
    }

    /**
     * Applies the open book's own text settings when it has them. Called once as the
     * book opens, before its first page; saves nothing.
     */
    fun useBookText(text: BookTextSettings?) {
        if (text == null) return
        _bookTextActive.value = true
        val updated = _settings.value.copy(epub = text.toEpubPreferences(isCustomFont))
        _settings.value = updated
        submitToNavigator(updated)
    }

    /**
     * Keeps the current text settings for the open book alone, or hands the book
     * back to the shared settings, which then apply again.
     */
    fun setBookTextActive(active: Boolean) {
        if (active == _bookTextActive.value) return
        _bookTextActive.value = active
        if (active) {
            saveBookText(_settings.value.epub.toBookTextSettings())
        } else {
            saveBookText(null)
            val updated = _settings.value.copy(epub = shared.epub)
            _settings.value = updated
            submitToNavigator(updated)
        }
    }

    /**
     * Applies a brightness override to the current settings and the window,
     * then persists. A null value restores the system default.
     */
    fun submitBrightness(value: Float?) {
        val updated = _settings.value.withBrightness(value)
        _settings.value = updated
        applyWindowBrightness(updated.brightness)
        shared = shared.withBrightness(value)
        save(shared)
    }

    /**
     * Keeps a new read aloud speed for the next book too. The navigator has nothing to
     * change for it, so only the state and the stored settings are updated.
     */
    fun submitTtsRate(rate: Float) {
        val clamped = clampTtsRate(rate)
        if (clamped == _settings.value.ttsRate) return
        _settings.value = _settings.value.copy(ttsRate = clamped)
        shared = shared.copy(ttsRate = clamped)
        save(shared)
    }

    /** Cycles through the available minimal HUD display modes and routes through [submit]. */
    fun cycleMinimalHudMode() {
        val current = _settings.value.minimalHudMode
        val modes = MinimalHudMode.entries
        val next = modes[(current.ordinal + 1) % modes.size]
        submit(_settings.value.copy(minimalHudMode = next))
    }
}