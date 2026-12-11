package com.jdluu.leafline.reader.session

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertSame
import org.junit.Test

class ChapterMarkupTest {

    private fun ensure(html: String) = String(ChapterMarkup.ensureHead(html.toByteArray()), Charsets.UTF_8)

    @Test
    fun `a chapter with a head is returned as the same bytes`() {
        val bytes = "<html><head><title>t</title></head><body>x</body></html>".toByteArray()
        assertSame(bytes, ChapterMarkup.ensureHead(bytes))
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
        val repaired = ChapterMarkup.ensureHead(text.toByteArray(Charsets.UTF_8))
        assertArrayEquals(
            "<html><head></head><body><p>café — 日本語 🍂</p></body></html>".toByteArray(Charsets.UTF_8),
            repaired
        )
    }

    private fun entities(html: String) =
        String(ChapterMarkup.strayCharacters(html.toByteArray(Charsets.UTF_8)), Charsets.UTF_8)

    @Test
    fun `html named entities become numeric references`() {
        assertEquals(
            "<p>A&#160;B &#8212; C &#169; D&#8230; &#8217;</p>",
            entities("<p>A&nbsp;B &mdash; C &copy; D&hellip; &rsquo;</p>")
        )
    }

    @Test
    fun `xml entities, numeric references and unknown names are left alone`() {
        val html = "<p>&amp; &lt; &gt; &quot; &apos; &#160; &#x2014; &#X2f; &madeup; &my-ent.1;</p>"
        assertEquals(html, entities(html))
    }

    @Test
    fun `a bare ampersand is escaped`() {
        assertEquals(
            "<p>Fish &amp; chips, &amp;nbsp &amp;; &amp;#; &amp;#x; &amp;#12a; AT&amp;T</p>",
            entities("<p>Fish & chips, &nbsp &; &#; &#x; &#12a; AT&T</p>")
        )
    }

    @Test
    fun `a bare ampersand in an attribute is escaped`() {
        assertEquals(
            "<a href=\"s?a=1&amp;b=2&amp;c=&#169;\">x</a>",
            entities("<a href=\"s?a=1&b=2&c=&copy;\">x</a>")
        )
    }

    @Test
    fun `cdata keeps its ampersands`() {
        val html = "<script><![CDATA[ if (a && b) { x = '&nbsp;' } ]]></script><p>a & b</p>"
        assertEquals(
            "<script><![CDATA[ if (a && b) { x = '&nbsp;' } ]]></script><p>a &amp; b</p>",
            entities(html)
        )
    }

    @Test
    fun `an unclosed cdata or an ampersand at the very end does not overrun`() {
        assertEquals("<p>a &amp;</p><![CDATA[ & ", entities("<p>a &</p><![CDATA[ & "))
        assertEquals("x&amp;", entities("x&"))
    }

    @Test
    fun `a chapter with no named entity is returned as the same bytes`() {
        val bytes = "<html><head/><body>Fish &amp; chips</body></html>".toByteArray()
        assertSame(bytes, ChapterMarkup.strayCharacters(bytes))
        assertSame(bytes, ChapterMarkup.repair(bytes))
    }

    @Test
    fun `entities next to utf-8 text and at the very end are rewritten`() {
        assertEquals("café&#160;日本&#8212;", entities("café&nbsp;日本&mdash;"))
    }

    @Test
    fun `repair fixes a missing head and entities together`() {
        val repaired = ChapterMarkup.repair("<html><body>A&nbsp;B</body></html>".toByteArray())
        assertEquals("<html><head></head><body>A&#160;B</body></html>", String(repaired))
    }

    @Test
    fun `a less-than that starts no markup is escaped`() {
        assertEquals(
            "<p>a &lt; b, I &lt;3 you, x &lt;= 5, &lt;-- arrow, end &lt;</p>",
            entities("<p>a < b, I <3 you, x <= 5, <-- arrow, end <</p>")
        )
    }

    @Test
    fun `real markup after a less-than is left alone`() {
        val html = "<?xml version=\"1.0\"?><!DOCTYPE html><html><head/><body><!-- c -->" +
            "<p:x>q</p:x><_a/><é/></body></html>"
        assertEquals(html, entities(html))
    }

    @Test
    fun `cdata keeps its less-thans`() {
        val html = "<script><![CDATA[ if (a < b) {} ]]></script>"
        assertEquals(html, entities(html))
    }

    private fun parsesAsXml(xml: String) {
        javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(org.xml.sax.InputSource(java.io.StringReader(xml)))
    }

    @Test
    fun `an html empty element left open is closed`() {
        val html = "<html><body><p>a<br>b<hr class=\"x\"><img src=\"a.png\" alt='1 > 0'></p></body></html>"
        val repaired = entities(html)
        assertEquals(
            "<html><body><p>a<br/>b<hr class=\"x\"/><img src=\"a.png\" alt='1 > 0'/></p></body></html>",
            repaired
        )
        parsesAsXml(repaired)
    }

    @Test
    fun `an empty element already closed or written with an end tag stays one element`() {
        assertEquals("<p>a<br/>b<br />c</p>", entities("<p>a<br/>b<br />c</p>"))
        val repaired = entities("<p>a<br></br>b<BR></BR >c</p>")
        assertEquals("<p>a<br/>b<BR/>c</p>", repaired)
        parsesAsXml(repaired)
    }

    @Test
    fun `elements that only start like an empty one are left alone`() {
        val html = "<p><b>bold</b><bdi>x</bdi><header>h</header><colgroup></colgroup><source/></p>"
        assertEquals(html, entities(html))
    }

    @Test
    fun `an ampersand inside an empty element's attribute is still escaped`() {
        val repaired = entities("<p><img src=\"a.png?x=1&y=2\"></p>")
        assertEquals("<p><img src=\"a.png?x=1&amp;y=2\"/></p>", repaired)
        parsesAsXml(repaired)
    }

    @Test
    fun `an open tag cut off at the end of the file is left as it is`() {
        val html = "<p>a<img src=\"a.png\""
        assertEquals(html, entities(html))
    }

    @Test
    fun `an element closed xhtml style is written out with an end tag`() {
        val repaired = entities("<h2><a id=\"letter4\"/>Letter 4</h2><p>x<span class='s' /></p><svg:path d=\"M0\"/>")
        assertEquals(
            "<h2><a id=\"letter4\"></a>Letter 4</h2><p>x<span class='s' ></span></p><svg:path d=\"M0\"></svg:path>",
            repaired
        )
        parsesAsXml("<r xmlns:svg=\"http://www.w3.org/2000/svg\">$repaired</r>")
    }

    @Test
    fun `a self-closed element keeps quoted slashes and still escapes its attributes`() {
        val repaired = entities("<div class=\"a/b\" data-u=\"?a=1&b=2\" title='x/>y'/>")
        assertEquals("<div class=\"a/b\" data-u=\"?a=1&amp;b=2\" title='x/>y'></div>", repaired)
        parsesAsXml(repaired)
    }

    @Test
    fun `a chapter whose only self-closed tags are empty elements is returned as the same bytes`() {
        val bytes = "<html><head><meta charset=\"utf-8\"/></head><body><p>a<br/>b<img src=\"a.png\" /></p></body></html>".toByteArray()
        assertSame(bytes, ChapterMarkup.repair(bytes))
    }

    private fun repaired(html: String) = String(ChapterMarkup.repair(html.toByteArray()), Charsets.UTF_8)

    @Test
    fun `a chapter with paragraphs and divs left open is rewritten as xhtml`() {
        val out = repaired(
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!DOCTYPE html>\n" +
                "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">" +
                "<head><title>T</title></head><body><section epub:type=\"chapter\"><div><p>One<p>Two & three</div>" +
                "<p>Caf\u00e9 \u2014 end</section></body></html>"
        )
        parsesAsXml(out)
        assertTrue(out, out.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
        assertTrue(out, out.contains("<p>One</p><p>Two &amp; three</p></div>"))
        assertTrue(out, out.contains("epub:type=\"chapter\""))
        assertTrue(out, out.contains("Caf\u00e9 \u2014 end"))
    }

    @Test
    fun `a fragment with no html element gets the xhtml namespace`() {
        val out = repaired("<p>One<p>Two")
        parsesAsXml(out)
        assertTrue(out, out.contains("<html xmlns=\"http://www.w3.org/1999/xhtml\">"))
        assertTrue(out, out.contains("<p>One</p><p>Two</p>"))
    }

    @Test
    fun `a well-formed chapter with an xhtml doctype is checked without fetching its dtd`() {
        val bytes = ("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.1//EN\" \"http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd\">\n" +
            "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>T</title></head><body><p>a</p></body></html>").toByteArray()
        assertTrue(ChapterMarkup.isWellFormed(bytes))
        assertSame(bytes, ChapterMarkup.repair(bytes))
    }

    @Test
    fun `an epub prefix used without its declaration is declared`() {
        val out = repaired(
            "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>T</title></head>" +
                "<body><section epub:type=\"chapter\"><p>One</p></section></body></html>"
        )
        assertTrue(out, out.contains("xmlns:epub=\"http://www.idpf.org/2007/ops\""))
        assertTrue(out, out.contains("epub:type=\"chapter\""))
        assertTrue(ChapterMarkup.isWellFormed(out.toByteArray()))
    }

    @Test
    fun `svg names keep their case when a chapter is rewritten`() {
        val out = repaired(
            "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>T</title></head><body><p>open" +
                "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><linearGradient id=\"g\"/></svg></body></html>"
        )
        assertTrue(out, out.contains("viewBox=\"0 0 10 10\""))
        assertTrue(out, out.contains("<linearGradient id=\"g\"></linearGradient>"))
        assertTrue(ChapterMarkup.isWellFormed(out.toByteArray()))
    }

    @Test
    fun `a chapter that declares entities is rebuilt without them`() {
        val entities = StringBuilder("<!ENTITY a0 \"lol\">")
        for (i in 1..9) entities.append("<!ENTITY a$i \"" + "&a${i - 1};".repeat(10) + "\">")
        val chapter = """<?xml version="1.0"?><!DOCTYPE html [$entities]>""" +
            """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head><body><p>&a9;</p></body></html>"""

        val repaired = ChapterMarkup.repair(chapter.encodeToByteArray()).decodeToString()

        assertTrue(repaired, "<!ENTITY" !in repaired)
        assertTrue(repaired, "lol" !in repaired)
        assertTrue(repaired, "]>" !in repaired)
        assertTrue(repaired, "<p>&amp;a9;</p>" in repaired)
        assertTrue(repaired, ChapterMarkup.isWellFormed(repaired.encodeToByteArray()))
    }

    @Test
    fun `a declared nbsp still reads as a space that does not break`() {
        val chapter = """<?xml version="1.0"?><!DOCTYPE html [<!ENTITY nbsp "&#160;">]>""" +
            """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head><body><p>a&nbsp;b</p></body></html>"""

        val repaired = ChapterMarkup.repair(chapter.encodeToByteArray()).decodeToString()

        assertTrue(repaired, "a\u00A0b" in repaired || "a&#160;b" in repaired || "a&#xa0;b" in repaired.lowercase())
        assertTrue(repaired, "]>" !in repaired && "<!ENTITY" !in repaired)
        assertTrue(repaired, repaired.startsWith("<?xml version=\"1.0\"?><!DOCTYPE html><html"))
    }
}
