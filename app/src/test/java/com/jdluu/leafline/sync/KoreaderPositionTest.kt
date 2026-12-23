package com.jdluu.leafline.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KoreaderPositionTest {

    private val chapter = page("<div><p>a</p></div><div><h2>b</h2><p>c</p><p>d <i>e</i></p></div><p>f</p>")

    @Test
    fun `finds elements the chapter has`() {
        for (path in listOf("/div[1]", "/div[1]/p[1]", "/div[2]/h2[1]", "/div[2]/p[2]", "/p[1]")) {
            assertTrue(path, KoreaderPosition.exists(path, chapter))
        }
    }

    @Test
    fun `refuses elements the chapter lacks`() {
        for (path in listOf("/div[3]", "/div[1]/p[2]", "/div[2]/p[3]", "/p[2]", "/div[1]/h2[1]", "/h2[1]")) {
            assertFalse(path, KoreaderPosition.exists(path, chapter))
        }
    }

    @Test
    fun `a chapter that is not well formed has no sure place`() {
        assertFalse(KoreaderPosition.exists("/p[1]", page("<p>a</p><p>b<div>c")))
        assertFalse(KoreaderPosition.exists("/p[1]", page("<p>a</p><br>")))
    }

    @Test
    fun `reads the page's answer and refuses anything that is not a path`() {
        assertEquals("/div[2]/p[14]", KoreaderPosition.pathFromScript("\"/div[2]/p[14]\""))
        for (answer in listOf(null, "null", "\"\"", "\"/div\"", "\"/div[0]\"", "\"/div[1].0\"", "\"/a[1]/../b[1]\"", "7")) {
            assertNull("$answer", KoreaderPosition.pathFromScript(answer))
        }
    }

    @Test
    fun `reads the path a saved position holds`() {
        assertEquals("/p[3]", KoreaderPosition.pathFromLocator("""{"locations":{"progression":0.5,"koreaderPath":"/p[3]"}}"""))
        assertNull(KoreaderPosition.pathFromLocator("""{"locations":{"progression":0.5}}"""))
        assertNull(KoreaderPosition.pathFromLocator("not json"))
    }

    private fun page(body: String) =
        """<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head><body>$body</body></html>"""
            .toByteArray()
}
