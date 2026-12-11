package com.jdluu.leafline.reader.search

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.resource.InMemoryResource
import org.readium.r2.shared.util.resource.content.HtmlResourceContentExtractor
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchSectionTitlesTest {

    private val entries = listOf(
        "cover.xhtml" to "Cover",
        "all.xhtml#c1" to "One",
        "all.xhtml#c2" to "Two",
        "all.xhtml#c3" to "Three",
        "end.xhtml" to "End"
    )
    private var measurements = 0
    private val titles = SearchSectionTitles(entries) { _, _ ->
        measurements++
        mapOf("c1" to 0.0, "c2" to 0.4, "c3" to 0.7)
    }

    private fun titleAt(href: String, progression: Double?) =
        runBlocking { titles.titleFor(href, progression, fallback = "Readium") }

    @Test
    fun `a match takes the last chapter that starts before it`() {
        assertEquals("One", titleAt("all.xhtml", 0.1))
        assertEquals("Two", titleAt("all.xhtml", 0.4))
        assertEquals("Two", titleAt("all.xhtml", 0.69))
        assertEquals("Three", titleAt("all.xhtml", 0.95))
    }

    @Test
    fun `files with one chapter and matches without a place keep Readium's title`() {
        assertEquals("Readium", titleAt("end.xhtml", 0.5))
        assertEquals("Readium", titleAt("all.xhtml", null))
        assertEquals(0, measurements)
    }

    @Test
    fun `each file is measured once`() {
        titleAt("all.xhtml", 0.1)
        titleAt("all.xhtml", 0.9)
        assertEquals(1, measurements)
    }

    @Test
    fun `a file that cannot be read keeps Readium's title`() {
        val unreadable = SearchSectionTitles(entries) { _, _ -> null }
        assertEquals("Readium", runBlocking { unreadable.titleFor("all.xhtml", 0.9, "Readium") })
    }

    @Test
    fun `anchor places match the text Readium searches`() = runBlocking {
        val paragraph = "<p>" + "word ".repeat(100) + "</p>"
        val html = """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head><body>""" +
            """<h2 id="c1">One</h2>$paragraph<h2 id="c2">Two</h2>$paragraph$paragraph""" +
            """<div><h2 id='c3' class="x">Three</h2></div>$paragraph</body></html>"""
        val extract: suspend (String) -> String? = { text ->
            InMemoryResource(text.encodeToByteArray(), AbsoluteUrl("file:///t.xhtml")!!)
                .let { HtmlResourceContentExtractor().extractText(it).getOrNull() }
        }
        val plain = extract(html)!!
        val positions = AnchorTextPositions.progressions(html, listOf("c1", "c2", "c3", "missing"), extract)!!

        assertEquals(setOf("c1", "c2", "c3"), positions.keys)
        for ((fragment, heading) in listOf("c1" to "One", "c2" to "Two", "c3" to "Three")) {
            val expected = plain.indexOf(heading).toDouble() / plain.length
            assertTrue("$fragment at ${positions[fragment]}, text has it at $expected",
                kotlin.math.abs(positions.getValue(fragment) - expected) < 0.01)
        }
    }

    @Test
    fun `a single file with hundreds of chapters places every one in order`() = runBlocking {
        val paragraph = "<p>" + "word ".repeat(200) + "</p>"
        val html = buildString {
            append("<html><body>")
            repeat(400) { i -> append("<h2 id=\"c$i\">Chapter $i</h2>"); repeat(8) { append(paragraph) } }
            append("</body></html>")
        }

        val progressions = AnchorTextPositions.progressions(html, (0 until 400).map { "c$it" }) { marked ->
            InMemoryResource(marked.encodeToByteArray(), AbsoluteUrl("file:///all.xhtml")!!)
                .let { HtmlResourceContentExtractor().extractText(it).getOrNull() }
        }!!

        assertEquals(400, progressions.size)
        val inOrder = (0 until 400).map { progressions.getValue("c$it") }
        assertEquals(inOrder.sorted(), inOrder)
        assertEquals(0.5, progressions.getValue("c200"), 0.01)
    }
}
