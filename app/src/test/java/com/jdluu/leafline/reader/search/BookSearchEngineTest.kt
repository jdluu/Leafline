package com.jdluu.leafline.reader.search

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.search.SearchService
import org.readium.r2.shared.publication.services.search.search
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Searches the two-chapter fixture with the real engine instead of a fake iterator. */
@OptIn(ExperimentalReadiumApi::class)
@RunWith(RobolectricTestRunner::class)
class BookSearchEngineTest {

    private val job = Job()
    private lateinit var publication: Publication
    private lateinit var searcher: BookSearcher

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val http = DefaultHttpClient()
        val retriever = AssetRetriever(context.contentResolver, http)
        val asset = retriever.retrieve(File("src/androidTest/assets/test-book.epub").absoluteFile).getOrElse { error("$it") }
        publication = PublicationOpener(DefaultPublicationParser(context, http, retriever, pdfFactory = null))
            .open(asset, allowUserInteraction = false, onCreatePublication = { useRegexSearch() }).getOrElse { error("$it") }
        searcher = BookSearcher(
            scope = CoroutineScope(job + Dispatchers.Default),
            searchFactory = { query, options ->
                publication.search(
                    query,
                    SearchService.Options(
                        caseSensitive = options.caseSensitive,
                        wholeWord = options.wholeWord,
                        regularExpression = options.regex
                    )
                )
            }
        )
    }

    @After
    fun tearDown() {
        job.cancel()
        publication.close()
    }

    @Test
    fun `finds a phrase in its chapter with its surroundings`() {
        val results = search("chapter 2")

        assertTrue("Should find matches", results.isNotEmpty())
        assertTrue(results.all { it.locatorJson.contains("ch2.xhtml") })
        assertTrue(results.first().excerptBefore.endsWith("lazy dog in "))
        assertEquals(results.size, search("lazy dog in chapter 2").size)
    }

    @Test
    fun `text that is not in the book finds nothing`() {
        assertEquals(emptyList<BookSearchResult>(), search("zeppelin"))
    }

    @Test
    fun `match case is respected`() {
        assertTrue(search("QUICK").isNotEmpty())
        assertTrue(search("QUICK", SearchOptions(caseSensitive = true)).isEmpty())
    }

    @Test
    fun `whole word is respected`() {
        assertTrue(search("qui").isNotEmpty())
        assertTrue(search("qui", SearchOptions(wholeWord = true)).isEmpty())
        assertTrue(search("quick", SearchOptions(wholeWord = true)).isNotEmpty())
    }

    @Test
    fun `regular expressions are respected`() {
        assertTrue(search("qu[a-z]+k").isEmpty())
        val matches = search("qu[a-z]+k", SearchOptions(regex = true))
        assertEquals(search("quick").size, matches.size)
        assertEquals("quick", matches.first().excerptMatch)
    }

    @Test
    fun `regular expressions combine with the other options`() {
        assertTrue(search("QU[A-Z]+K", SearchOptions(regex = true)).isNotEmpty())
        assertTrue(search("QU[A-Z]+K", SearchOptions(regex = true, caseSensitive = true)).isEmpty())
        assertTrue(search("qu.", SearchOptions(regex = true)).isNotEmpty())
        assertTrue(search("qu.", SearchOptions(regex = true, wholeWord = true)).isEmpty())
    }

    @Test
    fun `an expression that can match nothing only reports real matches`() {
        val matches = search("z*", SearchOptions(regex = true))

        assertTrue(matches.isNotEmpty())
        assertTrue(matches.all { it.excerptMatch.lowercase().all { letter -> letter == 'z' } })
    }

    @Test
    fun `a search can be limited to one chapter`() {
        val all = search("quick")
        val one = search("quick", SearchOptions(chapterHref = "OEBPS/ch1.xhtml"))

        assertTrue(one.isNotEmpty())
        assertTrue(one.size < all.size)
        assertTrue(one.all { it.locatorJson.contains("ch1.xhtml") })
    }

    private fun search(query: String, options: SearchOptions = SearchOptions()): List<BookSearchResult> =
        runBlocking {
            searcher.start(query, options)
            withTimeout(20_000) {
                searcher.state.first {
                    it.query == query && it.options == options && it.status is BookSearchStatus.Completed
                }
            }.results
        }
}
