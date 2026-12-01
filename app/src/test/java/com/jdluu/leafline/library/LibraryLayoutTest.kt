package com.jdluu.leafline.library

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryLayoutTest {

    @Test
    fun narrowPhoneUsesTwoColumns() {
        assertEquals(2, libraryGridColumnsForWidth(359))
    }

    @Test
    fun phoneUsesThreeColumns() {
        assertEquals(3, libraryGridColumnsForWidth(411))
        assertEquals(3, libraryGridColumnsForWidth(599))
    }

    @Test
    fun mediumWidthUsesFourColumns() {
        assertEquals(4, libraryGridColumnsForWidth(600))
        assertEquals(4, libraryGridColumnsForWidth(839))
    }

    @Test
    fun expandedWidthUsesFiveColumns() {
        assertEquals(5, libraryGridColumnsForWidth(840))
    }

    @Test
    fun largeSystemTextDropsAColumn() {
        assertEquals(2, libraryGridColumnsForWidth(411, fontScale = 1.3f))
        assertEquals(3, libraryGridColumnsForWidth(700, fontScale = 1.3f))
        assertEquals(4, libraryGridColumnsForWidth(900, fontScale = 1.3f))
    }

    @Test
    fun narrowPhoneStaysAtTwoAtAnyScale() {
        assertEquals(2, libraryGridColumnsForWidth(320, fontScale = 1.0f))
    }
}
