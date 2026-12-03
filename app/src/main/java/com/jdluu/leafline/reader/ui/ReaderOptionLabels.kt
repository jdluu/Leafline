package com.jdluu.leafline.reader.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jdluu.leafline.R
import com.jdluu.leafline.reader.ReaderStylePreset
import com.jdluu.leafline.reader.TapZoneLayout
import com.jdluu.leafline.reader.navigation.ReaderNavigationTab
import com.jdluu.leafline.reader.tts.TtsSleepOption
import com.jdluu.leafline.reader.tts.TtsSleepState
import com.jdluu.leafline.reader.tts.formatSleepCountdown
import com.jdluu.leafline.theme.HIGHLIGHT_TINTS
import com.jdluu.leafline.theme.HighlightTint

@get:StringRes
val ReaderNavigationTab.titleRes: Int
    get() = when (this) {
        ReaderNavigationTab.CONTENTS -> R.string.reader_contents
        ReaderNavigationTab.BOOKMARKS -> R.string.reader_bookmarks
        ReaderNavigationTab.HIGHLIGHTS -> R.string.reader_highlights
    }

@get:StringRes
val ReaderStylePreset.labelRes: Int
    get() = when (this) {
        ReaderStylePreset.BALANCED -> R.string.reader_preset_balanced
        ReaderStylePreset.BOOK_CLASSIC -> R.string.reader_preset_book_classic
        ReaderStylePreset.COMPACT -> R.string.reader_preset_compact
        ReaderStylePreset.ACCESSIBLE_DYSLEXIC -> R.string.reader_preset_dyslexic_friendly
        ReaderStylePreset.HIGH_LEGIBILITY -> R.string.reader_preset_high_legibility
    }

@get:StringRes
val TapZoneLayout.labelRes: Int
    get() = when (this) {
        TapZoneLayout.SYMMETRIC -> R.string.tap_zones_symmetric
        TapZoneLayout.NARROW_EDGES -> R.string.tap_zones_narrow_edges
        TapZoneLayout.WIDE_EDGES -> R.string.tap_zones_wide_edges
        TapZoneLayout.RIGHT_HANDED -> R.string.tap_zones_right_handed
        TapZoneLayout.LEFT_HANDED -> R.string.tap_zones_left_handed
    }

/** The layout's name with its left, center, and right widths. */
@get:StringRes
val TapZoneLayout.descriptionRes: Int
    get() = when (this) {
        TapZoneLayout.SYMMETRIC -> R.string.tap_zones_symmetric_description
        TapZoneLayout.NARROW_EDGES -> R.string.tap_zones_narrow_edges_description
        TapZoneLayout.WIDE_EDGES -> R.string.tap_zones_wide_edges_description
        TapZoneLayout.RIGHT_HANDED -> R.string.tap_zones_right_handed_description
        TapZoneLayout.LEFT_HANDED -> R.string.tap_zones_left_handed_description
    }

/** The colour's name in the swatch picker, matched by its stored hex value. */
@get:StringRes
val HighlightTint.labelRes: Int
    get() = when (HIGHLIGHT_TINTS.indexOfFirst { it.hex.equals(hex, ignoreCase = true) }) {
        0 -> R.string.highlight_amber
        1 -> R.string.highlight_yellow
        2 -> R.string.highlight_green
        3 -> R.string.highlight_blue
        4 -> R.string.highlight_pink
        else -> R.string.highlight_other
    }

/** What the sleep timer chip shows: a countdown while it runs, its name otherwise. */
@Composable
internal fun sleepTimerChipLabel(state: TtsSleepState): String = when {
    !state.isActive -> stringResource(R.string.sleep_timer_idle)
    state.option == TtsSleepOption.END_OF_CHAPTER -> stringResource(R.string.sleep_timer_end_of_chapter_short)
    else -> state.remainingSeconds?.let(::formatSleepCountdown)
        ?: stringResource(R.string.sleep_timer_minutes_short, state.option.minutes ?: 0)
}
