package com.jdluu.leafline.opds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpdsParserTest {

    private val sampleOpds1Xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom"
              xmlns:opds="http://opds-spec.org/2010/catalog">
          <id>https://example.com/opds</id>
          <title>Sample Catalog</title>
          <updated>2026-11-15T12:00:00Z</updated>
          <link rel="self" href="https://example.com/opds" type="application/atom+xml;profile=opds-catalog"/>
          <link rel="search" href="https://example.com/search?q={searchTerms}" type="application/atom+xml"/>
          <link rel="next" href="https://example.com/opds?page=2" type="application/atom+xml"/>
          <link rel="subsection" href="https://example.com/fiction.atom" type="application/atom+xml;profile=opds-catalog" title="Fiction"/>

          <entry>
            <id>urn:uuid:12345</id>
            <title>The Great Gatsby</title>
            <author><name>F. Scott Fitzgerald</name></author>
            <summary>A classic novel of the Jazz Age.</summary>
            <link rel="http://opds-spec.org/image" href="https://example.com/covers/gatsby.jpg" type="image/jpeg"/>
            <link rel="http://opds-spec.org/acquisition" href="https://example.com/epubs/gatsby.epub" type="application/epub+zip"/>
            <category term="Fiction" label="Fiction"/>
          </entry>
        </feed>
    """.trimIndent()

    private val sampleOpds2Json = """
        {
          "metadata": {
            "title": "OPDS 2 Catalog"
          },
          "links": [
            { "rel": "self", "href": "https://example.com/opds2", "type": "application/opds+json" }
          ],
          "navigation": [
            { "title": "Science Fiction", "href": "https://example.com/opds2/scifi", "type": "application/opds+json" }
          ],
          "publications": [
            {
              "metadata": {
                "title": "Dune",
                "author": "Frank Herbert",
                "description": "Epic science fiction masterpiece."
              },
              "links": [
                { "rel": "http://opds-spec.org/acquisition", "href": "https://example.com/dune.epub", "type": "application/epub+zip" }
              ],
              "images": [
                { "href": "https://example.com/dune_cover.jpg", "type": "image/jpeg" }
              ]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parseOpds1Feed_extractsCatalogFieldsAccurately() {
        val result = OpdsParser.parse(
            data = sampleOpds1Xml.toByteArray(Charsets.UTF_8),
            feedUrlString = "https://example.com/opds",
            isJson = false
        )

        assertEquals("Sample Catalog", result.title)
        assertEquals(1, result.books.size)

        val book = result.books[0]
        assertEquals("The Great Gatsby", book.title)
        assertEquals("F. Scott Fitzgerald", book.author)
        assertEquals("A classic novel of the Jazz Age.", book.summary)
        assertEquals("https://example.com/covers/gatsby.jpg", book.coverUrl)
        assertEquals("https://example.com/epubs/gatsby.epub", book.downloadUrl)
        assertTrue(book.categories.contains("Fiction"))

        assertEquals(1, result.navigationLinks.size)
        assertEquals("Fiction", result.navigationLinks[0].title)
        assertEquals("https://example.com/fiction.atom", result.navigationLinks[0].href)

        

        assertEquals("https://example.com/search?q={searchTerms}", result.searchTemplateUrl)
        assertEquals("https://example.com/opds?page=2", result.nextPageUrl)
    }

    @Test
    fun parseOpds2Feed_extractsJsonCatalogCorrectly() {
        val result = OpdsParser.parse(
            data = sampleOpds2Json.toByteArray(Charsets.UTF_8),
            feedUrlString = "https://example.com/opds2",
            isJson = true
        )

        assertEquals("OPDS 2 Catalog", result.title)
        assertEquals(1, result.navigationLinks.size)
        assertEquals("Science Fiction", result.navigationLinks[0].title)

        assertEquals(1, result.books.size)
        val book = result.books[0]
        assertEquals("Dune", book.title)
        assertEquals("https://example.com/dune.epub", book.downloadUrl)
    }

    private fun entryWithLinks(links: String) = OpdsParser.parse(
        data = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <id>c</id><title>Catalog</title><updated>2026-11-15T12:00:00Z</updated>
              <entry>
                <id>b</id><title>Book</title><updated>2026-11-15T12:00:00Z</updated>
                $links
              </entry>
            </feed>
        """.trimIndent().toByteArray(),
        feedUrlString = "https://example.com/opds/new"
    ).books.single()

    private fun acquisition(href: String, type: String?, kind: String = "") =
        """<link rel="http://opds-spec.org/acquisition$kind" href="$href" ${type?.let { "type=\"$it\"" }.orEmpty()}/>"""

    @Test
    fun theEpubIsChosenWhateverItsPlaceInTheList() {
        val book = entryWithLinks(
            acquisition("/dl/1/mobi", "application/x-mobipocket-ebook") +
                acquisition("/dl/1/pdf", "application/pdf") +
                acquisition("/dl/1/epub", "application/epub+zip")
        )

        assertEquals("https://example.com/dl/1/epub", book.downloadUrl)
    }

    @Test
    fun aBookWithoutAnEpubOffersNoDownload() {
        assertNull(entryWithLinks(acquisition("/dl/1/pdf", "application/pdf")).downloadUrl)
    }

    @Test
    fun aLinkThatDoesNotSayItsFormatIsStillOffered() {
        assertEquals("https://example.com/dl/1", entryWithLinks(acquisition("/dl/1", null)).downloadUrl)
    }

    @Test
    fun aSampleIsNotDownloadedAsTheBook() {
        val book = entryWithLinks(
            acquisition("/sample/1", "application/epub+zip", kind = "/sample") +
                acquisition("/dl/1", "application/epub+zip", kind = "/open-access")
        )

        assertEquals("https://example.com/dl/1", book.downloadUrl)
    }

    @Test
    fun theFullCoverWinsAndAThumbnailIsEnough() {
        val epub = acquisition("/dl/1", "application/epub+zip")
        val thumbnail = """<link rel="http://opds-spec.org/image/thumbnail" href="/thumb/1" type="image/jpeg"/>"""
        val full = """<link rel="http://opds-spec.org/image" href="/cover/1" type="image/jpeg"/>"""

        assertEquals("https://example.com/cover/1", entryWithLinks(epub + thumbnail + full).coverUrl)
        assertEquals("https://example.com/thumb/1", entryWithLinks(epub + thumbnail).coverUrl)
        assertNull(entryWithLinks(epub).coverUrl)
    }

    @Test
    fun anOpds2SearchTemplateKeepsItsPlaceholders() {
        val result = OpdsParser.parse(
            data = """
                {"metadata": {"title": "Catalog"},
                 "links": [{"rel": "search", "href": "/opds2/search{?query,title}", "templated": true}],
                 "publications": []}
            """.trimIndent().toByteArray(),
            feedUrlString = "https://example.com/opds2",
            isJson = true
        )

        assertEquals("https://example.com/opds2/search{?query,title}", result.searchTemplateUrl)
    }

    @Test
    fun aRelativeAtomSearchTemplateIsResolved() {
        val result = OpdsParser.parse(
            data = """
                <feed xmlns="http://www.w3.org/2005/Atom">
                  <id>c</id><title>Catalog</title><updated>2026-11-15T12:00:00Z</updated>
                  <link rel="search" href="/find?a=1&amp;q={searchTerms}" type="application/atom+xml"/>
                </feed>
            """.trimIndent().toByteArray(),
            feedUrlString = "https://example.com/opds"
        )

        assertEquals("https://example.com/find?a=1&q={searchTerms}", result.searchTemplateUrl)
    }

    private fun feedOf(entries: String) = OpdsParser.parse(
        data = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <id>c</id><title>Catalog</title><updated>2026-11-15T12:00:00Z</updated>
              $entries
            </feed>
        """.trimIndent().toByteArray(),
        feedUrlString = "https://example.com/opds"
    )

    @Test
    fun entriesWithoutAnIdButTheSameTitleStayDistinct() {
        val result = feedOf(
            """
            <entry><title>Persuasion</title><updated>2026-11-15T12:00:00Z</updated>
              <link rel="http://opds-spec.org/acquisition" href="/austen.epub" type="application/epub+zip"/></entry>
            <entry><title>Persuasion</title><updated>2026-11-15T12:00:00Z</updated>
              <link rel="http://opds-spec.org/acquisition" href="/cialdini.epub" type="application/epub+zip"/></entry>
            """
        )

        assertEquals(2, result.books.size)
        assertEquals(2, result.books.map { it.id }.toSet().size)
    }

    @Test
    fun anEntryListedTwiceOnOnePageAppearsOnce() {
        val entry = """
            <entry><id>urn:uuid:twice</id><title>Twice</title><updated>2026-11-15T12:00:00Z</updated>
              <link rel="http://opds-spec.org/acquisition" href="/twice.epub" type="application/epub+zip"/></entry>
        """

        assertEquals(listOf("urn:uuid:twice"), feedOf(entry + entry).books.map { it.id })
    }

    @Test
    fun anXhtmlContentDescriptionIsRead() {
        val book = feedOf(
            """
            <entry><title>Pride and Prejudice</title><updated>2026-11-15T12:00:00Z</updated>
              <content type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml">
                <p>This edition has images.</p><p>Summary: A novel of <a href="/x">manners</a>.</p>
              </div></content>
              <link rel="http://opds-spec.org/acquisition" href="/pp.epub" type="application/epub+zip"/></entry>
            """
        ).books.single()

        assertEquals("This edition has images.\n\nSummary: A novel of manners.", book.summary)
    }

    @Test
    fun eachEditionKeepsItsOwnDescription() {
        val books = feedOf(
            """
            <entry><id>urn:gutenberg:1342:2</id><title>Pride and Prejudice</title><updated>2026-11-15T12:00:00Z</updated>
              <content type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml"><p>This edition had all images removed.</p></div></content>
              <link rel="http://opds-spec.org/acquisition" href="/1342.epub.noimages" type="application/epub+zip"/></entry>
            <entry><title>Persuasion</title><updated>2026-11-15T12:00:00Z</updated>
              <summary>A plain summary.</summary>
              <link rel="http://opds-spec.org/acquisition" href="/105.epub" type="application/epub+zip"/></entry>
            <entry><title>Emma</title><updated>2026-11-15T12:00:00Z</updated>
              <content type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml"><p>No id, found by its download.</p></div></content>
              <link rel="http://opds-spec.org/acquisition" href="/158.epub" type="application/epub+zip"/></entry>
            """
        ).books

        assertEquals(
            listOf("This edition had all images removed.", "A plain summary.", "No id, found by its download."),
            books.map { it.summary }
        )
    }

    @Test
    fun aShelfSaysHowManyTitlesItHolds() {
        val result = OpdsParser.parse(
            data = """
                <feed xmlns="http://www.w3.org/2005/Atom" xmlns:thr="http://purl.org/syndication/thread/1.0">
                  <id>c</id><title>Catalog</title><updated>2026-11-15T12:00:00Z</updated>
                  <entry><id>s1</id><title>Science Fiction</title><updated>2026-11-15T12:00:00Z</updated>
                    <link rel="subsection" href="/sf" type="application/atom+xml;profile=opds-catalog;kind=acquisition" thr:count="42"/></entry>
                  <entry><id>s2</id><title>Poetry</title><updated>2026-11-15T12:00:00Z</updated>
                    <link rel="subsection" href="/poetry" type="application/atom+xml;profile=opds-catalog;kind=acquisition"/></entry>
                </feed>
            """.trimIndent().toByteArray(),
            feedUrlString = "https://example.com/opds"
        )

        assertEquals(listOf(42, null), result.navigationLinks.map { it.count })
    }

    @Test
    fun aShelfKeepsItsDescriptionAsASubtitle() {
        val links = feedOf(
            """
            <entry><id>https://example.com/1342.opds</id><title>Pride and Prejudice</title><updated>2026-11-15T12:00:00Z</updated>
              <content type="text">Jane Austen</content>
              <link type="application/atom+xml;profile=opds-catalog" rel="subsection" href="/ebooks/1342.opds"/></entry>
            <entry><id>https://example.com/plain</id><title>Plain</title><updated>2026-11-15T12:00:00Z</updated>
              <link type="application/atom+xml;profile=opds-catalog" rel="subsection" href="/plain"/></entry>
            """
        ).navigationLinks

        assertEquals(listOf("Jane Austen", null), links.map { it.subtitle })
    }

    @Test
    fun aWebPageIsNotACatalog() {
        val page = "<!doctype html><html><head><title>Calibre-Web</title></head><body><p>Sign in</p></body></html>"

        for (isJson in listOf(false, true)) {
            val error = runCatching {
                OpdsParser.parse(page.toByteArray(), "https://example.com/", isJson = isJson)
            }.exceptionOrNull()

            assertTrue("isJson=$isJson gave $error", error is OpdsNotAFeedException)
        }
    }

    @Test
    fun jsonThatIsNotAFeedIsNotACatalogEither() {
        val error = runCatching {
            OpdsParser.parse("""{"status":"ok"}""".toByteArray(), "https://example.com/api", isJson = true)
        }.exceptionOrNull()

        assertTrue("gave $error", error is OpdsNotAFeedException)
    }

    @Test
    fun anAtomFeedServedAsJsonStillReads() {
        val result = OpdsParser.parse(sampleOpds1Xml.toByteArray(), "https://example.com/opds", isJson = true)

        assertEquals("Sample Catalog", result.title)
        assertEquals(listOf("The Great Gatsby"), result.books.map { it.title })
    }

    @Test
    fun aCoverAddressStampedWithATimeStillShows() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <id>urn:booklore:catalog:all</id>
              <title>All Books</title>
              <entry>
                <title>Stamped</title>
                <id>urn:booklore:book:930</id>
                <link href="/api/v1/opds/930/download?fileId=930" rel="http://opds-spec.org/acquisition" type="application/epub+zip"/>
                <link rel="http://opds-spec.org/image" href="/api/v1/opds/930/cover?2026-12-13T04:50:10Z" type="image/jpeg"/>
                <link rel="http://opds-spec.org/image/thumbnail" href="/api/v1/opds/930/thumb?2026-12-13T04:50:10Z" type="image/jpeg"/>
              </entry>
              <entry>
                <title>No id</title>
                <link href="/api/v1/opds/931/download?fileId=931" rel="http://opds-spec.org/acquisition" type="application/epub+zip"/>
                <link rel="http://opds-spec.org/image/thumbnail" href="/api/v1/opds/931/cover?2026-12-13T04:50:11Z" type="image/jpeg"/>
              </entry>
              <entry>
                <title>No cover</title>
                <id>urn:booklore:book:932</id>
                <link href="/api/v1/opds/932/download?fileId=932" rel="http://opds-spec.org/acquisition" type="application/epub+zip"/>
              </entry>
            </feed>
        """.trimIndent()

        val result = OpdsParser.parse(xml.toByteArray(), "https://books.example/api/v1/opds/catalog?page=1&size=50")

        assertEquals(
            listOf(
                "https://books.example/api/v1/opds/930/cover?2026-12-13T04:50:10Z",
                "https://books.example/api/v1/opds/931/cover?2026-12-13T04:50:11Z",
                null
            ),
            result.books.map { it.coverUrl }
        )
    }

    @Test
    fun aShelfKeepsTheTotalItsCatalogGives() {
        val page = """
            <feed xmlns="http://www.w3.org/2005/Atom" xmlns:opensearch="http://a9.com/-/spec/opensearch/1.1/">
              <id>all</id>
              <title>All Books</title>
              <opensearch:totalResults>481</opensearch:totalResults>
              <opensearch:itemsPerPage>2</opensearch:itemsPerPage>
              <link rel="next" href="/catalog?page=2" type="application/atom+xml"/>
              <entry><title>One</title><id>urn:b:1</id><link rel="http://opds-spec.org/acquisition" href="/1.epub" type="application/epub+zip"/></entry>
              <entry><title>Two</title><id>urn:b:2</id><link rel="http://opds-spec.org/acquisition" href="/2.epub" type="application/epub+zip"/></entry>
            </feed>
        """.trimIndent()

        val result = OpdsParser.parse(page.toByteArray(), "https://books.example/catalog?page=1")

        assertEquals(481, result.totalBooks)
        assertEquals(481, result.unshownTotal)
        assertNull(result.copy(totalBooks = 2).unshownTotal)
    }

    @Test
    fun aShelfOfShelvesHasNoBookTotal() {
        val authors = """
            <feed xmlns="http://www.w3.org/2005/Atom" xmlns:opensearch="http://a9.com/-/spec/opensearch/1.1/">
              <id>authors</id>
              <title>Authors</title>
              <opensearch:totalResults>93</opensearch:totalResults>
              <entry><title>Austen</title><id>a1</id><link rel="subsection" href="/catalog?author=Austen" type="application/atom+xml;profile=opds-catalog;kind=acquisition"/></entry>
            </feed>
        """.trimIndent()

        val result = OpdsParser.parse(authors.toByteArray(), "https://books.example/authors")

        assertNull(result.totalBooks)
    }

    @Test
    fun aCatalogWithoutATotalShowsOnlyWhatLoaded() {
        val result = OpdsParser.parse(sampleOpds1Xml.toByteArray(), "https://example.com/opds")

        assertNull(result.totalBooks)
        assertNull(result.unshownTotal)
    }

    @Test
    fun anOpds2ShelfKeepsItsNumberOfItems() {
        val json = """
            {
              "metadata": { "title": "All", "numberOfItems": 120 },
              "links": [{ "rel": "next", "href": "https://books.example/all?page=2", "type": "application/opds+json" }],
              "publications": [{
                "metadata": { "title": "Dune" },
                "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "https://books.example/dune.epub", "type": "application/epub+zip" }]
              }]
            }
        """.trimIndent()

        val result = OpdsParser.parse(json.toByteArray(), "https://books.example/all", isJson = true)

        assertEquals(120, result.totalBooks)
    }

    @Test
    fun aGrimmoryEntryKeepsItsSeriesAndNumber() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <id>all</id>
              <title>All Books</title>
              <entry>
                <title>A Kingdom of Flesh and Fire</title>
                <id>urn:booklore:book:930</id>
                <author><name>Jennifer L. Armentrout</name></author>
                <author><name>Jennifer L. Armentrout</name></author>
                <meta property="belongs-to-collection" id="series">Blood and Ash</meta>
                <meta property="group-position" refines="#series">2.0</meta>
                <link href="/api/v1/opds/930/download?fileId=930" rel="http://opds-spec.org/acquisition" type="application/epub+zip"/>
              </entry>
              <entry>
                <title>Standalone</title>
                <id>urn:booklore:book:931</id>
                <link href="/api/v1/opds/931/download?fileId=931" rel="http://opds-spec.org/acquisition" type="application/epub+zip"/>
              </entry>
            </feed>
        """.trimIndent()

        val result = OpdsParser.parse(xml.toByteArray(), "https://books.example/api/v1/opds/catalog")

        val (series, standalone) = result.books
        assertEquals("Blood and Ash", series.series)
        assertEquals(2.0, series.seriesPosition!!, 0.0)
        assertEquals(listOf("Jennifer L. Armentrout"), series.authors)
        assertEquals("Jennifer L. Armentrout", series.author)
        assertNull(standalone.series)
    }

    @Test
    fun anOpds2PublicationKeepsItsSeries() {
        val json = """
            {
              "metadata": { "title": "Shelf" },
              "publications": [{
                "metadata": {
                  "title": "Dune Messiah",
                  "author": "Frank Herbert",
                  "belongsTo": { "series": { "name": "Dune", "position": 2 } }
                },
                "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "https://books.example/messiah.epub", "type": "application/epub+zip" }]
              }]
            }
        """.trimIndent()

        val book = OpdsParser.parse(json.toByteArray(), "https://books.example/shelf", isJson = true).books.single()

        assertEquals("Dune", book.series)
        assertEquals(2.0, book.seriesPosition!!, 0.0)
        assertEquals(listOf("Frank Herbert"), book.authors)
    }

    @Test
    fun anEntryDescriptionWrittenAsHtmlReadsAsText() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom" xmlns:dc="http://purl.org/dc/terms/">
              <id>all</id>
              <title>All Books</title>
              <entry>
                <title>Flesh and Fire</title>
                <id>urn:booklore:book:930</id>
                <published>2020-09-01T00:00:00Z</published>
                <dc:publisher>Blue Box Press</dc:publisher>
                <dc:language>en</dc:language>
                <category term="Fantasy"/>
                <category term="Romance"/>
                <category term="fantasy"/>
                <summary>&lt;p&gt;A &lt;b&gt;legend&lt;/b&gt; comes alive.&lt;/p&gt;&lt;p&gt;Book two &amp;amp; more.&lt;/p&gt;</summary>
                <link href="/930.epub" rel="http://opds-spec.org/acquisition" type="application/epub+zip"/>
              </entry>
              <entry>
                <title>Gutenberg style</title>
                <id>urn:b:2</id>
                <content type="html">&lt;p&gt;First line&lt;br/&gt;second line&lt;/p&gt;</content>
                <link href="/2.epub" rel="http://opds-spec.org/acquisition" type="application/epub+zip"/>
              </entry>
            </feed>
        """.trimIndent()

        val (grimmory, html) = OpdsParser.parse(xml.toByteArray(), "https://books.example/catalog").books

        assertEquals("A legend comes alive.\n\nBook two & more.", grimmory.summary)
        assertEquals("First line\nsecond line", html.summary)
        assertEquals(listOf("Fantasy", "Romance"), grimmory.categories)
        assertEquals("Blue Box Press", grimmory.publisher)
        assertEquals("en", grimmory.language)
        assertEquals(2020, grimmory.publishedYear)
    }

    @Test
    fun `an acquisition link's length becomes the book's size`() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom"><id>f</id><title>Shelf</title><updated>2026-01-01T00:00:00Z</updated>
              <entry><id>urn:1</id><title>Sized</title><updated>2026-01-01T00:00:00Z</updated>
                <link rel="http://opds-spec.org/acquisition" type="application/pdf" length="9" href="/1.pdf"/>
                <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" length="123456" href="/1.epub"/></entry>
              <entry><id>urn:2</id><title>Unsized</title><updated>2026-01-01T00:00:00Z</updated>
                <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/2.epub"/></entry>
            </feed>
        """.trimIndent()

        val books = OpdsParser.parse(xml.toByteArray(), "https://books.test/opds", isJson = false).books

        assertEquals(listOf(123456L, null), books.map { it.sizeBytes })
    }
}
