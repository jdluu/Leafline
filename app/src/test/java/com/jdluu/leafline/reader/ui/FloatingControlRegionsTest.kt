package com.jdluu.leafline.reader.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingControlRegionsTest {

    private val regions = FloatingControlRegions()

    @Test
    fun aPointOnARegisteredControlIsCaught() {
        regions.update("jump_notice", FloatingControlRegions.Region(100f, 2000f, 900f, 2140f))

        assertTrue(regions.contains(700f, 2070f))
        assertFalse(regions.contains(700f, 1500f))
    }

    @Test
    fun anEmptySnackbarHostCatchesNothing() {
        regions.update("snackbar", FloatingControlRegions.Region(540f, 2200f, 540f, 2200f))

        assertFalse(regions.contains(540f, 2200f))
    }

    @Test
    fun aRemovedControlNoLongerCatchesTouches() {
        regions.update("jump_notice", FloatingControlRegions.Region(0f, 0f, 100f, 100f))
        regions.remove("jump_notice")

        assertFalse(regions.contains(50f, 50f))
    }
}
