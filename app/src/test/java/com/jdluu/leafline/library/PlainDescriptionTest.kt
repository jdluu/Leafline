package com.jdluu.leafline.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlainDescriptionTest {

    @Test
    fun plainTextStaysAsItIs() {
        assertEquals("A quiet book.", PlainDescription.of("  A quiet book. "))
    }

    @Test
    fun paragraphsBecomeBlankLineSeparatedText() {
        assertEquals(
            "First part, in bold.\n\nSecond part.",
            PlainDescription.of("<p>First part, <b>in bold</b>.</p>\n<p>Second   part.</p>")
        )
    }

    @Test
    fun entitiesAndBreaksAreText() {
        assertEquals("Tom & Jerry\n“Quoted” — yes", PlainDescription.of("Tom &amp; Jerry<br/>&ldquo;Quoted&rdquo; &mdash; yes"))
    }

    @Test
    fun listsKeepTheirItems() {
        assertEquals("Includes:\n\n• One\n• Two", PlainDescription.of("<div>Includes:</div><ul><li>One</li><li>Two</li></ul>"))
    }

    @Test
    fun onlyMarkupIsNothing() {
        assertNull(PlainDescription.of("<p> </p><br>"))
        assertNull(PlainDescription.of("   "))
        assertNull(PlainDescription.of(null))
    }

    @Test
    fun aLoneAngleBracketIsKept() {
        assertEquals("1 < 2 and 3 > 2", PlainDescription.of("1 < 2 and 3 > 2"))
    }
}
