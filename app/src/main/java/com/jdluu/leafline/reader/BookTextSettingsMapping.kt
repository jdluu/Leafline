package com.jdluu.leafline.reader

import com.jdluu.leafline.library.data.BookTextSettings
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.shared.ExperimentalReadiumApi

/*
 * The Readium side of a book's own text settings. Every EPUB preference the reader
 * sheet edits is part of how a book is set, so a book's settings carry all of them;
 * the theme and brightness live outside [EpubPreferences] and stay shared.
 */

@OptIn(ExperimentalReadiumApi::class)
fun EpubPreferences.toBookTextSettings(): BookTextSettings = BookTextSettings(
    fontFamily = fontFamily?.name,
    fontSize = fontSize,
    lineHeight = lineHeight,
    pageMargins = pageMargins,
    publisherStyles = publisherStyles,
    scroll = scroll,
    hyphens = hyphens,
    columnCount = columnCount?.name
)

/**
 * The EPUB preferences [settings] describe. A font that is no longer installed,
 * or a column count this version does not know, falls back to the default.
 */
@OptIn(ExperimentalReadiumApi::class)
fun BookTextSettings.toEpubPreferences(isCustomFont: (String) -> Boolean = { false }): EpubPreferences {
    val restored = EpubPreferences(
        fontFamily = fontFamily?.let { fontFamilyFromStoredName(it, isCustomFont) },
        fontSize = fontSize?.let(::snapFontSize),
        lineHeight = lineHeight,
        pageMargins = pageMargins?.let(::snapPageMargins),
        publisherStyles = publisherStyles,
        scroll = scroll,
        hyphens = hyphens,
        columnCount = columnCount?.let { name -> ColumnCount.entries.firstOrNull { it.name == name } }
    )
    return if (restored.publisherStyles == true) restored.withStyleMode(StyleMode.PUBLISHER) else restored
}
