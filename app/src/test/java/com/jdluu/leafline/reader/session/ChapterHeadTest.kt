package com.jdluu.leafline.reader.session

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChapterHeadTest {

    private fun ensure(html: String) = String(ChapterHead.ensure(html.toByteArray()), Charsets.UTF_8)

    @Test
    fun `a chapter with a head is returned as the same bytes`() {
        val bytes = "<html><head><title>t</title></head><body>x</body></html>".toByteArray()
        assertSame(bytes, ChapterHead.ensure(bytes))
    }

    @Test
    fun `a head with attributes or in capitals counts`() {
        listOf("<HTML><HEAD></HEAD><BODY/></HTML>", "<html><head profile=\"p\"></head></html>").forEach {
            assertEquals(it, ensure(it))
        }
    }

    @Test
    fun `a missing head goes right after the opening html tag`() {
        assertEquals(
            "<?xml version=\"1.0\"?><html xmlns=\"http://www.w3.org/1999/xhtml\"><head></head><body><p>x</p></body></html>",
            ensure("<?xml version=\"1.0\"?><html xmlns=\"http://www.w3.org/1999/xhtml\"><body><p>x</p></body></html>")
        )
    }

    @Test
    fun `a header element is not mistaken for a head`() {
        assertEquals(
            "<html><head></head><body><header>h</header></body></html>",
            ensure("<html><body><header>h</header></body></html>")
        )
    }

    @Test
    fun `a fragment with no html tag gets a head at the start`() {
        assertEquals("<head></head><p>x</p>", ensure("<p>x</p>"))
    }

    @Test
    fun `utf-8 text passes through byte for byte`() {
        val text = "<html><body><p>café — 日本語 🍂</p></body></html>"
        val repaired = ChapterHead.ensure(text.toByteArray(Charsets.UTF_8))
        assertArrayEquals(
            "<html><head></head><body><p>café — 日本語 🍂</p></body></html>".toByteArray(Charsets.UTF_8),
            repaired
        )
    }

    @Test
    fun `the prefix check finds a head and misses a header`() {
        assertEquals(true, ChapterHead.hasHead("<html><head/></html>".toByteArray()))
        assertEquals(false, ChapterHead.hasHead("<html><body><header/>".toByteArray()))
    }
}
