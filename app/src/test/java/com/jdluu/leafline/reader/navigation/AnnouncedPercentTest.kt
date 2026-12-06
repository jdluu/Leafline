package com.jdluu.leafline.reader.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class AnnouncedPercentTest {

    @Test
    fun `announces the whole percent through the book`() {
        assertEquals(42, announcedPercent("""{"locations":{"totalProgression":0.42}}"""))
    }

    @Test
    fun `rounds to the nearest percent`() {
        assertEquals(43, announcedPercent("""{"locations":{"totalProgression":0.426}}"""))
    }

    @Test
    fun `the end of the book is one hundred percent`() {
        assertEquals(100, announcedPercent("""{"locations":{"totalProgression":1.0}}"""))
    }

    @Test
    fun `missing progression announces nothing`() {
        assertEquals(-1, announcedPercent("""{"locations":{}}"""))
        assertEquals(-1, announcedPercent(null))
    }
}
