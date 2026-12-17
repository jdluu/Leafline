package com.jdluu.leafline.reader

import com.jdluu.leafline.reader.theme.ReaderTheme
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.shared.ExperimentalReadiumApi

val READER_FONT_FAMILIES: List<Pair<FontFamily?, String>> = listOf(
    null to "Original",
    FontFamily.SERIF to "Serif",
    FontFamily.SANS_SERIF to "Sans",
    FontFamily.MONOSPACE to "Monospace",
    FontFamily.OPEN_DYSLEXIC to "OpenDyslexic",
    FontFamily.ACCESSIBLE_DFA to "Accessible DfA",
    FontFamily.IA_WRITER_DUOSPACE to "iA Writer Duospace"
)

fun fontFamilyFromStoredName(name: String, isCustomFont: (String) -> Boolean = { false }): FontFamily? {
    return READER_FONT_FAMILIES.firstOrNull { it.first?.name == name }?.first
        ?: if (isCustomFont(name)) FontFamily(name) else null
}

const val PAGE_MARGINS_DEFAULT = 0.5

const val PAGE_MARGINS_MIN = 0.5

const val PAGE_MARGINS_MAX = 1.5

const val PAGE_MARGINS_STEP = 0.25

fun clampPageMargins(value: Double): Double {
    return value.coerceIn(PAGE_MARGINS_MIN, PAGE_MARGINS_MAX)
}

fun snapPageMargins(value: Double): Double {
    val snapped = kotlin.math.round(value / PAGE_MARGINS_STEP) * PAGE_MARGINS_STEP
    return clampPageMargins(snapped)
}

const val FONT_SIZE_DEFAULT = 1.0

const val FONT_SIZE_MIN = 0.8

const val FONT_SIZE_MAX = 1.6

const val FONT_SIZE_STEP = 0.1

fun clampFontSize(value: Double): Double {
    return value.coerceIn(FONT_SIZE_MIN, FONT_SIZE_MAX)
}

fun snapFontSize(value: Double): Double {
    val snapped = kotlin.math.round(value / FONT_SIZE_STEP) * FONT_SIZE_STEP
    return clampFontSize(kotlin.math.round(snapped * 100) / 100)
}

enum class StyleMode {
    PUBLISHER,
    CUSTOM
}

/**
 * Maps the raw publisher-styles flag to its style mode. Readium keeps the publisher's
 * styles when the flag is unset and then ignores line height and hyphenation, so unset
 * has to count as publisher for a change to either to take effect.
 */
fun styleModeFor(publisherStyles: Boolean?): StyleMode {
    return if (publisherStyles == false) StyleMode.CUSTOM else StyleMode.PUBLISHER
}

@OptIn(ExperimentalReadiumApi::class)
fun EpubPreferences.withStyleMode(mode: StyleMode): EpubPreferences {
    return when (mode) {
        StyleMode.PUBLISHER -> copy(
            fontFamily = null,
            lineHeight = null,
            pageMargins = null,
            hyphens = null,
            publisherStyles = true
        )
        StyleMode.CUSTOM -> copy(publisherStyles = false)
    }
}

data class TapZoneConfig(
    val leftZone: TapZoneAction = TapZoneAction.PREVIOUS_PAGE,
    val centerZone: TapZoneAction = TapZoneAction.TOGGLE_MENU,
    val rightZone: TapZoneAction = TapZoneAction.NEXT_PAGE
) {
    companion object {
        val DEFAULT = TapZoneConfig()

        val REVERSED = TapZoneConfig(
            leftZone = TapZoneAction.NEXT_PAGE,
            rightZone = TapZoneAction.PREVIOUS_PAGE
        )
    }
}

enum class PageTurnAnimation(val animated: Boolean) {
    NONE(false),
    SLIDE(true)
}

fun pageTurnIsAnimated(
    animation: PageTurnAnimation,
    systemAnimatorDurationScale: Float
): Boolean {
    return animation.animated && systemAnimatorDurationScale != 0f
}

const val BRIGHTNESS_MIN = 0.05f

const val BRIGHTNESS_MAX = 1.0f

fun clampBrightness(value: Float): Float {
    return value.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
}

const val TTS_RATE_MIN = 0.5f

const val TTS_RATE_MAX = 3.0f

fun clampTtsRate(value: Float): Float = if (value.isNaN()) 1.0f else value.coerceIn(TTS_RATE_MIN, TTS_RATE_MAX)

fun ReaderSettings.withBrightness(value: Float?): ReaderSettings {
    return copy(brightness = value?.let(::clampBrightness))
}

enum class MinimalHudMode {
    CHAPTER_AND_PERCENT,
    PERCENT_ONLY,
    TIME_REMAINING,
    CHAPTER_ONLY
}

@OptIn(ExperimentalReadiumApi::class)
data class ReaderSettings(
    val epub: EpubPreferences = EpubPreferences(),
    val theme: ReaderTheme? = null,
    val tapZoneConfig: TapZoneConfig = TapZoneConfig.DEFAULT,
    val pageTurnAnimation: PageTurnAnimation = PageTurnAnimation.SLIDE,
    val brightness: Float? = null,
    val previewFootnotes: Boolean = true,
    val keepScreenOn: Boolean = true,
    val orientation: ReaderOrientation = ReaderOrientation.AUTO,
    val showMinimalHud: Boolean = true,
    val minimalHudMode: MinimalHudMode = MinimalHudMode.CHAPTER_AND_PERCENT,
    val hapticFeedback: Boolean = false,
    val volumeKeyNavigation: Boolean = true,
    val invertVolumeKeys: Boolean = false,
    val fullScreen: Boolean = false,
    val ttsRate: Float = 1.0f
)

enum class ReaderOrientation {
    AUTO,
    PORTRAIT,
    LANDSCAPE
}

enum class TapZone {
    LEFT,
    CENTER,
    RIGHT
}

enum class TapZoneAction {
    PREVIOUS_PAGE,
    NEXT_PAGE,
    TOGGLE_MENU,
    NONE
}

fun tapZoneAt(fraction: Float): TapZone {
    val clamped = fraction.coerceIn(0f, 1f)
    return when {
        clamped < 1f / 3f -> TapZone.LEFT
        clamped > 2f / 3f -> TapZone.RIGHT
        else -> TapZone.CENTER
    }
}

fun tapZoneAction(zone: TapZone, config: TapZoneConfig): TapZoneAction {
    return when (zone) {
        TapZone.LEFT -> config.leftZone
        TapZone.CENTER -> config.centerZone
        TapZone.RIGHT -> config.rightZone
    }
}

/**
 * Resolves the effective action of a tap on [zone], where [scrollModeOn]
 * indicates whether the publication renders in continuous scroll mode.
 *
 * Page-turn actions are disabled while scrolling: Readium 3.3.0 exposes no
 * public screenful-scroll hook for scroll mode, so reusing its page-turn
 * navigation cannot be relied on to step a viewport. Resolving page turns to
 * [TapZoneAction.NONE] leaves such taps unconsumed so the navigator webview
 * keeps default handling; vertical pan gestures remain the way to move through
 * the content. Menu toggles and none keep working unchanged.
 *
 * In a right-to-left publication the next page lies to the left, the way a swipe
 * already turns it, so [rightToLeft] swaps the two page turns.
 */
fun effectiveTapZoneAction(
    zone: TapZone,
    config: TapZoneConfig,
    scrollModeOn: Boolean,
    rightToLeft: Boolean = false
): TapZoneAction {
    val action = tapZoneAction(zone, config)
    return when (action) {
        TapZoneAction.PREVIOUS_PAGE, TapZoneAction.NEXT_PAGE -> when {
            scrollModeOn -> TapZoneAction.NONE
            !rightToLeft -> action
            action == TapZoneAction.NEXT_PAGE -> TapZoneAction.PREVIOUS_PAGE
            else -> TapZoneAction.NEXT_PAGE
        }
        else -> action
    }
}
