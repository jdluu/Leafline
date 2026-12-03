package com.jdluu.leafline.reader.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActiveTocFragmentTest {

    @Test
    fun `only anchors in the current file are asked about, in contents order`() {
        val toc = listOf("a.xhtml#one", "b.xhtml", "b.xhtml#two", "b.xhtml#three", "c.xhtml#four")

        assertEquals(listOf("two", "three"), ActiveTocFragment.candidates(toc, "b.xhtml"))
        assertEquals(emptyList<String>(), ActiveTocFragment.candidates(toc, "cover.xhtml"))
    }

    @Test
    fun `anchor names are passed to the page as quoted data`() {
        assertTrue(ActiveTocFragment.script(listOf("a\"); evil(")).contains("""["a\"); evil("]"""))
        assertTrue(ActiveTocFragment.script(listOf("one"), "b\"); evil(").contains(""", "b\"); evil(");"""))
        assertTrue(ActiveTocFragment.script(listOf("one")).contains("""["one"], "");"""))
    }

    @Test
    fun `an anchor, no anchor yet, and a page still loading are told apart`() {
        assertEquals("two", ActiveTocFragment.parse("\"two\""))
        assertEquals("", ActiveTocFragment.parse("\"\""))
        assertNull(ActiveTocFragment.parse("null"))
        assertNull(ActiveTocFragment.parse(null))
    }
}
