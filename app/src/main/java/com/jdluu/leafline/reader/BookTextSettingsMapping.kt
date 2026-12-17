package com.jdluu.leafline.reader

import com.jdluu.leafline.library.data.BookTextSettings
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.shared.ExperimentalReadiumApi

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
