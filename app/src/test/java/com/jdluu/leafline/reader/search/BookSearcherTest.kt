package com.jdluu.leafline.reader.search

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.LocatorCollection
import org.readium.r2.shared.publication.services.search.SearchIterator
import org.readium.r2.shared.util.Try
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BookSearcherTest {

    private class FakeSearchIterator(
        private val pages: List<List<Locator>>
    ) : SearchIterator {
        private var index = 0
        var closed = false

        override val resultCount: Int? = pages.sumOf { it.size }

        override suspend fun next(): Try<LocatorCollection?, org.readium.r2.shared.publication.services.search.SearchError> {
            if (index >= pages.size) return Try.success(null)
            val page = pages[index++]
            return Try.success(LocatorCollection(locators = page))
        }

        override fun close() {
            closed = true
        }
    }

    private fun makeLocator(href: String, text: String, title: String? = null): Locator {
        return Locator(
            href = org.readium.r2.shared.util.Url(href)!!,
            mediaType = org.readium.r2.shared.util.mediatype.MediaType.XHTML,
            title = title,
            text = Locator.Text(highlight = text, before = "", after = "")
        )
    }

    @Test
    fun `search completes with results`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val loc1 = makeLocator("chapter1.xhtml", "Match one")
        val loc2 = makeLocator("chapter2.xhtml", "Match two")
        val iterator = FakeSearchIterator(listOf(listOf(loc1, loc2)))

        var capturedOptions: SearchOptions? = null
        val searcher = BookSearcher(
            scope = this,
            backgroundDispatcher = testDispatcher,
            searchFactory = { _, opts ->
                capturedOptions = opts
                iterator
            }
        )

        searcher.start("Match")
        advanceUntilIdle()

        val state = searcher.state.value
        assertEquals("Match", state.query)
        assertTrue(state.status is BookSearchStatus.Completed)
        assertEquals(2, (state.status as BookSearchStatus.Completed).resultCount)
        assertEquals(2, state.results.size)
        assertTrue(iterator.closed)
    }

    @Test
    fun `a search stops at the result limit and reads no further chapters`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        var pagesRead = 0
        val pages = List(5) { chapter -> List(3) { makeLocator("c$chapter.xhtml", "e") } }
        val iterator = object : SearchIterator {
            var closed = false
            override suspend fun next(): Try<LocatorCollection?, org.readium.r2.shared.publication.services.search.SearchError> {
                if (pagesRead >= pages.size) return Try.success(null)
                return Try.success(LocatorCollection(locators = pages[pagesRead++]))
            }
            override fun close() {
                closed = true
            }
        }
        val searcher = BookSearcher(
            scope = this,
            backgroundDispatcher = testDispatcher,
            searchFactory = { _, _ -> iterator },
            maxResults = 4
        )

        searcher.start("e")
        advanceUntilIdle()

        val state = searcher.state.value
        assertEquals(BookSearchStatus.Completed(resultCount = 4, reachedLimit = true), state.status)
        assertEquals(4, state.results.size)
        assertEquals(2, pagesRead)
        assertTrue(state.results.all { searcher.locatorFor(it.id) != null })
        assertTrue(iterator.closed)
    }

    @Test
    fun `a search under the limit does not say it was cut short`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val searcher = BookSearcher(
            scope = this,
            backgroundDispatcher = testDispatcher,
            searchFactory = { _, _ -> FakeSearchIterator(listOf(List(4) { makeLocator("c.xhtml", "e") })) },
            maxResults = 4
        )

        searcher.start("e")
        advanceUntilIdle()

        assertEquals(BookSearchStatus.Completed(resultCount = 4, reachedLimit = false), searcher.state.value.status)
    }

    @Test
    fun `search passes custom search options to factory`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        var capturedOptions: SearchOptions? = null

        val searcher = BookSearcher(
            scope = this,
            backgroundDispatcher = testDispatcher,
            searchFactory = { _, opts ->
                capturedOptions = opts
                FakeSearchIterator(emptyList())
            }
        )

        val options = SearchOptions(caseSensitive = true, wholeWord = true)
        searcher.start("Test", options)
        advanceUntilIdle()

        assertEquals(options, capturedOptions)
    }

    @Test
    fun `search with chapterHref filters results to target chapter`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val loc1 = makeLocator("OEBPS/chapter1.xhtml", "Match in ch1")
        val loc2 = makeLocator("OEBPS/chapter2.xhtml", "Match in ch2")
        val iterator = FakeSearchIterator(listOf(listOf(loc1, loc2)))

        val searcher = BookSearcher(
            scope = this,
            backgroundDispatcher = testDispatcher,
            searchFactory = { _, _ -> iterator }
        )

        val options = SearchOptions(chapterHref = "OEBPS/chapter1.xhtml")
        searcher.start("Match", options)
        advanceUntilIdle()

        val state = searcher.state.value
        assertEquals(1, state.results.size)
        assertEquals("Match in ch1", state.results[0].excerptMatch)
    }


    @Test
    fun `reset clears search state and locators`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val loc = makeLocator("ch1.xhtml", "Found")
        val searcher = BookSearcher(
            scope = this,
            backgroundDispatcher = testDispatcher,
            searchFactory = { _, _ -> FakeSearchIterator(listOf(listOf(loc))) }
        )

        searcher.start("Found")
        advanceUntilIdle()
        assertEquals(1, searcher.state.value.results.size)

        searcher.reset()
        advanceUntilIdle()

        assertEquals(BookSearchStatus.Idle, searcher.state.value.status)
        assertTrue(searcher.state.value.results.isEmpty())
    }

    @Test
    fun `a chapter that can't be read keeps the matches found before it`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val iterator = object : SearchIterator {
            private var calls = 0
            override val resultCount: Int? = null
            override suspend fun next(): Try<LocatorCollection?, org.readium.r2.shared.publication.services.search.SearchError> =
                if (calls++ == 0) {
                    Try.success(LocatorCollection(locators = listOf(makeLocator("chapter1.xhtml", "lantern"))))
                } else {
                    Try.failure(
                        org.readium.r2.shared.publication.services.search.SearchError.Reading(
                            org.readium.r2.shared.util.data.ReadError.Decoding("broken chapter")
                        )
                    )
                }
            override fun close() = Unit
        }
        val searcher = BookSearcher(
            scope = this,
            backgroundDispatcher = testDispatcher,
            searchFactory = { _, _ -> iterator }
        )

        searcher.start("lantern")
        advanceUntilIdle()

        val state = searcher.state.value
        assertEquals(
            BookSearchStatus.Failed("Part of this book couldn't be searched, so some matches may be missing."),
            state.status
        )
        assertEquals("lantern", state.results.single().excerptMatch)
        assertEquals("chapter1.xhtml", searcher.locatorFor(0)?.href.toString())
    }

    @Test
    fun `a replaced search that finishes late does not overwrite the new one`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val releaseOld = CompletableDeferred<Unit>()
        // Stands in for an engine that does not notice it was cancelled.
        val slowIterator = object : SearchIterator {
            private val pages = FakeSearchIterator(listOf(listOf(makeLocator("old.xhtml", "old"))))
            override val resultCount: Int? = null
            override suspend fun next() = withContext(NonCancellable) {
                releaseOld.await()
                pages.next()
            }
            override fun close() = Unit
        }
        val searcher = BookSearcher(
            scope = this,
            backgroundDispatcher = testDispatcher,
            searchFactory = { query, _ ->
                if (query == "old") {
                    slowIterator
                } else {
                    FakeSearchIterator(listOf(listOf(makeLocator("new.xhtml", "new"))))
                }
            }
        )

        searcher.start("old")
        advanceUntilIdle()
        searcher.start("new")
        advanceUntilIdle()
        releaseOld.complete(Unit)
        advanceUntilIdle()

        assertEquals("new", searcher.state.value.query)
        assertEquals("new", searcher.state.value.results.single().excerptMatch)
        assertEquals("new.xhtml", searcher.locatorFor(0)?.href.toString())
    }
}
