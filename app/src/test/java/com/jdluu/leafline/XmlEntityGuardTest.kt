package com.jdluu.leafline

import com.jdluu.leafline.opds.OpdsNotAFeedException
import com.jdluu.leafline.opds.OpdsParser
import com.jdluu.leafline.opds.OpdsSearchTemplate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class XmlEntityGuardTest {

    /** Ten levels of ten-fold entities: 714 bytes that expand to about 3 GB of text. */
    private val billionLaughs: String = buildString {
        append("<?xml version=\"1.0\"?>\n<!DOCTYPE feed [\n")
        append("<!ENTITY a0 \"lollollollollollollollollollol\">\n")
        for (i in 1..9) append("<!ENTITY a$i \"" + "&a${i - 1};".repeat(10) + "\">\n")
        append("]>\n<feed xmlns=\"http://www.w3.org/2005/Atom\"><title>&a8;</title><id>x</id>")
        append("<entry><title>&a8;</title><id>e</id></entry></feed>")
    }

    private val plainFeed = """<?xml version="1.0" encoding="UTF-8"?>
<feed xmlns="http://www.w3.org/2005/Atom"><title>Shelf</title><id>x</id>
<link rel="search" href="/search?q={searchTerms}" type="application/atom+xml"/>
<entry><title>Book &amp; more</title><id>e</id></entry></feed>"""

    @Test
    fun anEntityBombIsSpottedInUtf8AndUtf16() {
        assertTrue(XmlEntityGuard.declaresEntities(billionLaughs.toByteArray(Charsets.UTF_8)))
        assertTrue(XmlEntityGuard.declaresEntities(billionLaughs.toByteArray(Charsets.UTF_16)))
        assertTrue(XmlEntityGuard.declaresEntities(billionLaughs.toByteArray(Charsets.UTF_16LE)))
    }

    @Test
    fun ordinaryFeedsAndStandardEscapesPass() {
        assertFalse(XmlEntityGuard.declaresEntities(plainFeed.toByteArray()))
        val withDoctypeOnly = "<!DOCTYPE feed>\n" + plainFeed.substringAfter("?>")
        assertFalse(XmlEntityGuard.declaresEntities(withDoctypeOnly.toByteArray()))
    }

    @Test(timeout = 10_000)
    fun theParserRefusesAnEntityBombQuickly() {
        for (isJson in listOf(false, true)) {
            val error = runCatching {
                OpdsParser.parse(billionLaughs.toByteArray(), "https://example.com/feed.xml", isJson = isJson)
            }.exceptionOrNull()
            assertTrue("isJson=$isJson gave $error", error is OpdsNotAFeedException)
        }
    }

    @Test(timeout = 10_000)
    fun aSearchDescriptionWithAnEntityBombOffersNoTemplate() {
        // The template comes before the bomb, so only the guard keeps it from being read.
        val description = billionLaughs
            .replace(
                "<feed xmlns=\"http://www.w3.org/2005/Atom\">",
                "<OpenSearchDescription xmlns=\"http://a9.com/-/spec/opensearch/1.1/\">" +
                    "<Url type=\"application/atom+xml\" template=\"https://example.com/s?q={searchTerms}\"/>"
            )
            .replace("</feed>", "</OpenSearchDescription>")
        assertNull(OpdsSearchTemplate.fromDescription(description.toByteArray(), "https://example.com/os.xml"))
    }

    @Test
    fun anOrdinaryFeedStillParses() {
        val result = OpdsParser.parse(plainFeed.toByteArray(), "https://example.com/feed.xml")
        assertTrue(result.title == "Shelf")
    }
}
