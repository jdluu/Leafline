package com.jdluu.leafline.reader

import com.jdluu.leafline.reader.theme.ReaderTheme
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.shared.ExperimentalReadiumApi

/**
 * Selectable EPUB font families offered by the reader settings sheet, backed by
 * the generic font stacks Readium maps inside publications. A null family keeps
 * the publisher font untouched ("Original"); the accessible stacks (OpenDyslexic,
 * Accessible DfA, iA Writer Duospace) are bundled by Readium itself. The CSS cursive
 * and fantasy stacks are left out: each phone maps them to a different font.
 */
val READER_FONT_FAMILIES: List<Pair<FontFamily?, String>> = listOf(
    null to "Original",
    FontFamily.SERIF to "Serif",
    FontFamily.SANS_SERIF to "Sans",
    FontFamily.MONOSPACE to "Monospace",
    FontFamily.OPEN_DYSLEXIC to "OpenDyslexic",
    FontFamily.ACCESSIBLE_DFA to "Accessible DfA",
    FontFamily.IA_WRITER_DUOSPACE to "iA Writer Duospace"
)

/**
 * Resolves a persisted font family name against [READER_FONT_FAMILIES] or custom fonts.
 * Returns null for unknown names so stale stored values fall back to the original font.
 */
fun fontFamilyFromStoredName(name: String, isCustomFont: (String) -> Boolean = { false }): FontFamily? {
    return READER_FONT_FAMILIES.firstOrNull { it.first?.name == name }?.first
        ?: if (isCustomFont(name)) FontFamily(name) else null
}

/** Default page margin fraction applied around the reading surface. */
const val PAGE_MARGINS_DEFAULT = 0.5

/** Lowest page margin fraction allowed by the reader stepper. */
const val PAGE_MARGINS_MIN = 0.5

/** Highest page margin fraction allowed by the reader stepper. */
const val PAGE_MARGINS_MAX = 1.5

/** Increment used by the reader margin stepper. */
const val PAGE_MARGINS_STEP = 0.25

/** Clamps a page margin into the supported range. */
fun clampPageMargins(value: Double): Double {
    return value.coerceIn(PAGE_MARGINS_MIN, PAGE_MARGINS_MAX)
}

/** Snaps a page margin to the nearest stepper increment inside the supported range. */
fun snapPageMargins(value: Double): Double {
    val snapped = kotlin.math.round(value / PAGE_MARGINS_STEP) * PAGE_MARGINS_STEP
    return clampPageMargins(snapped)
}

/** Default reading text scale, matching Readium's own default. */
const val FONT_SIZE_DEFAULT = 1.0

/** Smallest reading text scale allowed by the reader stepper. */
const val FONT_SIZE_MIN = 0.8

/** Largest reading text scale allowed by the reader stepper. */
const val FONT_SIZE_MAX = 1.6

/** Increment used by the reader text size stepper. */
const val FONT_SIZE_STEP = 0.1

/** Clamps a reading text scale into the supported range. */
fun clampFontSize(value: Double): Double {
    return value.coerceIn(FONT_SIZE_MIN, FONT_SIZE_MAX)
}

/** Snaps a reading text scale to the nearest stepper increment inside the supported range. */
fun snapFontSize(value: Double): Double {
    val snapped = kotlin.math.round(value / FONT_SIZE_STEP) * FONT_SIZE_STEP
    return clampFontSize(kotlin.math.round(snapped * 100) / 100)
}

/** Whether a publication renders with its publisher styles or reader overrides. */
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

/**
 * Rebuilds these EPUB preferences for [mode]. Publisher mode clears the custom
 * typography overrides so Readium renders the publication's own styles;
 * custom mode keeps the reader-controlled values and disables publisher styles.
 */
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

/**
 * Tap zone layout geometry defining the horizontal distribution of the left,
 * center, and right zones across the reader screen.
 */
enum class TapZoneLayout {
    /** Classic equal thirds: 33% left, 34% center, 33% right. */
    SYMMETRIC,
    /** Slim edge zones (20% / 60% / 20%) to avoid accidental page turns. */
    NARROW_EDGES,
    /** Wide edge zones (40% / 20% / 40%) for easy page turning. */
    WIDE_EDGES,
    /** Dominant right turn zone (15% left, 15% center, 70% right) for one-handed right reading. */
    RIGHT_HANDED,
    /** Dominant left turn zone (70% left, 15% center, 15% right) for one-handed left reading. */
    LEFT_HANDED
}

/**
 * Per-zone configuration of what a tap does over the reading surface: each of
 * the three horizontal zones maps to one [TapZoneAction]. DEFAULT mirrors the
 * conventional left-back, right-forward layout; REVERSED swaps the sides for
 * left-handed use or right-to-left publications.
 */
data class TapZoneConfig(
    val leftZone: TapZoneAction = TapZoneAction.PREVIOUS_PAGE,
    val centerZone: TapZoneAction = TapZoneAction.TOGGLE_MENU,
    val rightZone: TapZoneAction = TapZoneAction.NEXT_PAGE,
    val layout: TapZoneLayout = TapZoneLayout.SYMMETRIC
) {
    companion object {
        /** Conventional mapping: left turns back, right turns forward. */
        val DEFAULT = TapZoneConfig()

        /** Swapped side zones for left-handed use or right-to-left publications. */
        val REVERSED = TapZoneConfig(
            leftZone = TapZoneAction.NEXT_PAGE,
            rightZone = TapZoneAction.PREVIOUS_PAGE
        )
    }
}

/**
 * Page turn animation used when navigating through tap zones. SLIDE animates
 * the turn; NONE jumps straight to the target page.
 */
enum class PageTurnAnimation(val animated: Boolean) {
    NONE(false),
    SLIDE(true)
}

/**
 * Resolves whether a page turn may animate. The stored choice only applies
 * while the OS runs animations: when the system removes them (animator
 * duration scale zeroed out, e.g. via the Remove Animations accessibility
 * toggle or developer options), page turns snap instantly regardless of the
 * preference. Any nonzero scale keeps animations available. A user-facing
 * reduce-motion setting forces instant turns regardless of the OS setting.
 */
fun pageTurnIsAnimated(
    animation: PageTurnAnimation,
    systemAnimatorDurationScale: Float,
    reduceMotion: Boolean = false
): Boolean {
    if (reduceMotion) return false
    return animation.animated && systemAnimatorDurationScale != 0f
}

/**
 * Lowest window brightness override allowed by the reader slider. Keeping the
 * floor slightly above zero prevents a fully black screen on devices where an
 * absolute zero override is unusable.
 */
const val BRIGHTNESS_MIN = 0.05f

/** Highest window brightness override allowed by the reader slider. */
const val BRIGHTNESS_MAX = 1.0f

/** Clamps a raw brightness value into the range allowed by the reader slider. */
fun clampBrightness(value: Float): Float {
    return value.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
}

/**
 * Returns a copy of these settings with the brightness override replaced by
 * [value], clamped into [BRIGHTNESS_MIN]..[BRIGHTNESS_MAX]. A null value
 * restores the system default; the system-wide brightness setting is never
 * modified.
 */
fun ReaderSettings.withBrightness(value: Float?): ReaderSettings {
    return copy(brightness = value?.let(::clampBrightness))
}

/**
 * Toggles the sepia quick control shown next to the brightness slider in the
 * reader overlay. Engaging it switches the theme to sepia and records the
 * current theme so disengaging restores exactly what the user had, including
 * an unset theme. Picking a theme in the settings sheet stays authoritative;
 * it becomes the new restore target on the next engage. A remembered sepia
 * restore target is ignored so a corrupt store cannot wedge the toggle in
 * sepia.
 */
fun toggleSepia(settings: ReaderSettings): ReaderSettings {
    val current = settings.theme
    return if (current == ReaderTheme.SEPIA) {
        settings.copy(
            theme = settings.preSepiaTheme.takeUnless { it == ReaderTheme.SEPIA },
            preSepiaTheme = null
        )
    } else {
        settings.copy(
            theme = ReaderTheme.SEPIA,
            preSepiaTheme = current
        )
    }
}

/**
 * Display format modes for the minimal reading footer shown when menus are hidden.
 */
enum class MinimalHudMode {
    /** Both chapter title and percentage (e.g. "Chapter 3 • 42%"). */
    CHAPTER_AND_PERCENT,
    /** Reading percentage only (e.g. "42%"). */
    PERCENT_ONLY,
    /** Estimated remaining reading time (e.g. "~25 min left"). */
    TIME_REMAINING,
    /** Chapter title only (e.g. "Chapter 3"). */
    CHAPTER_ONLY
}

/**
 * Everything persisted by [ReaderPreferencesStore]: the Readium EPUB
 * preferences plus the Leafline-specific interaction settings. The theme is
 * held as a [ReaderTheme] outside [epub] so the domain stays independent of
 * Readium; it is converted at the Android boundary where preferences are
 * submitted to the navigator.
 */
@OptIn(ExperimentalReadiumApi::class)
data class ReaderSettings(
    val epub: EpubPreferences = EpubPreferences(),
    /**
     * Selected reading theme, or null to keep the Readium default.
     */
    val theme: ReaderTheme? = null,
    val tapZoneConfig: TapZoneConfig = TapZoneConfig.DEFAULT,
    val pageTurnAnimation: PageTurnAnimation = PageTurnAnimation.SLIDE,
    /**
     * Per-app window brightness override in [BRIGHTNESS_MIN]..[BRIGHTNESS_MAX],
     * or null to follow the system brightness setting.
     */
    val brightness: Float? = null,
    /**
     * Theme restored by the sepia quick control on disengage, or null to
     * restore an unset theme. Only meaningful while the theme is sepia.
     */
    val preSepiaTheme: ReaderTheme? = null,
    /**
     * When true, page-turn animations are disabled and nonessential reader
     * animations are suppressed regardless of the OS animator scale. Defaults
     * to false; the initial value from a cold start is determined by the
     * system remove-animations accessibility setting.
     */
    val reduceMotion: Boolean = false,
    /**
     * When true, tapping an internal footnote/endnote link displays a modal
     * preview sheet instead of immediately navigating away from the reading position.
     */
    val previewFootnotes: Boolean = true,
    /**
     * When true, keeps the display awake while the reader activity is in foreground.
     */
    val keepScreenOn: Boolean = true,
    /**
     * Screen orientation policy inside the reading view.
     */
    val orientation: ReaderOrientation = ReaderOrientation.AUTO,
    /**
     * When true, displays an unobtrusive minimal footer with current chapter and
     * progress at the bottom of the reading view when menus are hidden.
     */
    val showMinimalHud: Boolean = true,
    val minimalHudMode: MinimalHudMode = MinimalHudMode.CHAPTER_AND_PERCENT,
    /**
     * When true, emits subtle haptic feedback when turning pages via edge taps
     * or volume keys.
     */
    val hapticFeedback: Boolean = false,
    /**
     * When true, physical volume buttons can be used to navigate pages.
     */
    val volumeKeyNavigation: Boolean = true,
    /**
     * When true, inverts volume button navigation (Volume Up advances, Volume Down goes back).
     */
    val invertVolumeKeys: Boolean = false,
    /**
     * When true, hides the status and navigation bars while the page has the screen.
     */
    val fullScreen: Boolean = false
)

/** Screen orientation policy inside the reading view. */
enum class ReaderOrientation {
    AUTO,
    PORTRAIT,
    LANDSCAPE
}

/** Horizontal tap zones spanning the reader screen from left to right. */
enum class TapZone {
    LEFT,
    CENTER,
    RIGHT
}

/** Action triggered by a tap zone. */
enum class TapZoneAction {
    PREVIOUS_PAGE,
    NEXT_PAGE,
    TOGGLE_MENU,
    NONE
}

/** Maps a horizontal position (0..1 across the screen) to its tap zone based on [layout]. */
fun tapZoneAt(fraction: Float, layout: TapZoneLayout = TapZoneLayout.SYMMETRIC): TapZone {
    val clamped = fraction.coerceIn(0f, 1f)
    return when (layout) {
        TapZoneLayout.SYMMETRIC -> when {
            clamped < 1f / 3f -> TapZone.LEFT
            clamped > 2f / 3f -> TapZone.RIGHT
            else -> TapZone.CENTER
        }
        TapZoneLayout.NARROW_EDGES -> when {
            clamped < 0.20f -> TapZone.LEFT
            clamped > 0.80f -> TapZone.RIGHT
            else -> TapZone.CENTER
        }
        TapZoneLayout.WIDE_EDGES -> when {
            clamped < 0.40f -> TapZone.LEFT
            clamped > 0.60f -> TapZone.RIGHT
            else -> TapZone.CENTER
        }
        TapZoneLayout.RIGHT_HANDED -> when {
            clamped < 0.15f -> TapZone.LEFT
            clamped < 0.30f -> TapZone.CENTER
            else -> TapZone.RIGHT
        }
        TapZoneLayout.LEFT_HANDED -> when {
            clamped < 0.70f -> TapZone.LEFT
            clamped < 0.85f -> TapZone.CENTER
            else -> TapZone.RIGHT
        }
    }
}

/** Resolves the action configured for a tap zone under the given configuration. */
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
