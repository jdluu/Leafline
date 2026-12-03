package com.jdluu.leafline.reader.ui

import com.jdluu.leafline.library.LibrarySort
import com.jdluu.leafline.library.ProgressFilter
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.reader.ReaderStylePreset
import com.jdluu.leafline.reader.TapZoneLayout
import com.jdluu.leafline.reader.navigation.ReaderNavigationTab
import com.jdluu.leafline.theme.HIGHLIGHT_TINTS
import com.jdluu.leafline.theme.HighlightTint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import androidx.compose.ui.graphics.Color
import com.jdluu.leafline.R
import com.jdluu.leafline.library.labelRes as libraryLabelRes

/** Every option shown to the reader has its own name, so no two options read alike. */
class OptionLabelsTest {

    private fun assertDistinct(ids: List<Int>) = assertEquals(ids, ids.distinct())

    @Test
    fun libraryOptionsHaveTheirOwnNames() {
        assertDistinct(LibrarySort.entries.map { it.libraryLabelRes })
        assertDistinct(ProgressFilter.entries.map { it.libraryLabelRes })
        assertDistinct(ReadingStatus.entries.map { it.libraryLabelRes })
    }

    @Test
    fun readerOptionsHaveTheirOwnNames() {
        assertDistinct(ReaderNavigationTab.entries.map { it.titleRes })
        assertDistinct(ReaderStylePreset.entries.map { it.labelRes })
        assertDistinct(TapZoneLayout.entries.map { it.labelRes })
        assertDistinct(TapZoneLayout.entries.map { it.descriptionRes })
    }

    @Test
    fun everyHighlightColourHasItsOwnName() {
        val ids = HIGHLIGHT_TINTS.map { it.labelRes }
        assertDistinct(ids)
        ids.forEach { assertNotEquals(R.string.highlight_other, it) }
    }

    @Test
    fun anUnknownColourGetsTheGenericName() {
        val unknown = HighlightTint("Teal", "#55008080", Color(0xFF008080), Color(0x55008080))
        assertEquals(R.string.highlight_other, unknown.labelRes)
    }
}
