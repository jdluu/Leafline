package com.jdluu.leafline.reader

import com.jdluu.leafline.library.data.BookTextSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.shared.ExperimentalReadiumApi

@OptIn(ExperimentalReadiumApi::class)
class BookTextSettingsMappingTest {

    @Test
    fun `every text preference survives the round trip`() {
        val preferences = EpubPreferences(
            fontFamily = FontFamily.SERIF,
            fontSize = 1.4,
            lineHeight = 1.6,
            pageMargins = 1.5,
            publisherStyles = false,
            scroll = true,
            hyphens = false,
            columnCount = ColumnCount.TWO
        )

        assertEquals(preferences, preferences.toBookTextSettings().toEpubPreferences())
    }

    @Test
    fun `a font that is no longer installed falls back to the default`() {
        val restored = BookTextSettings(fontFamily = "Removed Font").toEpubPreferences { false }

        assertNull(restored.fontFamily)
    }

    @Test
    fun `an installed custom font is kept`() {
        val restored = BookTextSettings(fontFamily = "My Font").toEpubPreferences { it == "My Font" }

        assertEquals(FontFamily("My Font"), restored.fontFamily)
    }

    @Test
    fun `an unknown column count falls back to the default`() {
        assertNull(BookTextSettings(columnCount = "THREE").toEpubPreferences().columnCount)
    }

    @Test
    fun `publisher styles restore as the publisher style mode`() {
        val restored = BookTextSettings(publisherStyles = true, lineHeight = 1.8).toEpubPreferences()

        assertEquals(
            EpubPreferences(publisherStyles = true, lineHeight = 1.8).withStyleMode(StyleMode.PUBLISHER),
            restored
        )
    }
}
