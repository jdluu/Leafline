package com.jdluu.leafline.opds

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Android ships its own XML parser, so the JVM tests alone cannot vouch for catalog parsing. */
@RunWith(AndroidJUnit4::class)
class OpdsCatalogXmlTest {

    @Test
    fun catalogBooksKeepTheirCoverAndEpub() {
        val feed = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <id>c</id><title>Catalog</title><updated>2026-11-15T12:00:00Z</updated>
              <link rel="search" href="/find?a=1&amp;q={searchTerms}" type="application/atom+xml"/>
              <entry>
                <id>b</id><title>Book</title><updated>2026-11-15T12:00:00Z</updated>
                <link rel="http://opds-spec.org/image/thumbnail" href="/thumb.jpg" type="image/jpeg"/>
                <link rel="http://opds-spec.org/acquisition" href="/book.pdf" type="application/pdf"/>
                <link rel="http://opds-spec.org/acquisition" href="/book/epub" type="application/epub+zip"/>
              </entry>
            </feed>
        """.trimIndent()

        val result = OpdsParser.parse(feed.toByteArray(), "https://example.com/opds")

        assertEquals("https://example.com/find?a=1&q={searchTerms}", result.searchTemplateUrl)
        assertEquals("https://example.com/thumb.jpg", result.books.single().coverUrl)
        assertEquals("https://example.com/book/epub", result.books.single().downloadUrl)
    }

    @Test
    fun searchDescriptionIsRead() {
        val description = """
            <?xml version="1.0" encoding="UTF-8"?>
            <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
              <Url type="text/html" template="/opds/search/{searchTerms}"/>
              <Url type="application/atom+xml" template="/opds/search?query={searchTerms}"/>
            </OpenSearchDescription>
        """.trimIndent()

        assertEquals(
            "https://example.com/opds/search?query={searchTerms}",
            OpdsSearchTemplate.fromDescription(description.toByteArray(), "https://example.com/opds/osd")
        )
    }
}
