package com.jdluu.leafline.reader

import com.jdluu.leafline.library.data.BookTextSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ReaderSettingsController(
    initialSettings: ReaderSettings,
    private val submitToNavigator: (ReaderSettings) -> Unit,
    private val applyWindowBrightness: (Float?) -> Unit,
    private val applyKeepScreenOn: (Boolean) -> Unit = {},
    private val applyOrientation: (ReaderOrientation) -> Unit = {},
    private val applyThemeBackground: (com.jdluu.leafline.reader.theme.ReaderTheme?) -> Unit = {},
    private val save: (ReaderSettings) -> Unit,
    private val saveBookText: (BookTextSettings?) -> Unit = {},
    private val isCustomFont: (String) -> Boolean = { false }
) {

    private val _settings = MutableStateFlow(initialSettings)

    private var shared: ReaderSettings = initialSettings

    private val _bookTextActive = MutableStateFlow(false)

    val bookTextActive: StateFlow<Boolean> = _bookTextActive.asStateFlow()

    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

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

    fun useBookText(text: BookTextSettings?) {
        if (text == null) return
        _bookTextActive.value = true
        val updated = _settings.value.copy(epub = text.toEpubPreferences(isCustomFont))
        _settings.value = updated
        submitToNavigator(updated)
    }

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

    fun submitBrightness(value: Float?) {
        val updated = _settings.value.withBrightness(value)
        _settings.value = updated
        applyWindowBrightness(updated.brightness)
        shared = shared.withBrightness(value)
        save(shared)
    }

    fun submitTtsRate(rate: Float) {
        val clamped = clampTtsRate(rate)
        if (clamped == _settings.value.ttsRate) return
        _settings.value = _settings.value.copy(ttsRate = clamped)
        shared = shared.copy(ttsRate = clamped)
        save(shared)
    }

    fun cycleMinimalHudMode() {
        val current = _settings.value.minimalHudMode
        val modes = MinimalHudMode.entries
        val next = modes[(current.ordinal + 1) % modes.size]
        submit(_settings.value.copy(minimalHudMode = next))
    }
}