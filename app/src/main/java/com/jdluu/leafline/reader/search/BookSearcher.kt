package com.jdluu.leafline.reader.search

import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.search.SearchIterator
import org.readium.r2.shared.publication.services.search.search

/**
 * Runs searches over the currently open publication with the Readium search
 * service.
 *
 * Searches execute on [backgroundDispatcher] and stream result pages into a
 * single [BookSearchState]. Starting a new search cancels and closes the
 * previous one, so the UI can debounce input freely. Emissions from a stale
 * run never overwrite the state of a newer run.
 */
@OptIn(ExperimentalReadiumApi::class)
class BookSearcher(
    private val scope: CoroutineScope,
    private val backgroundDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val searchFactory: suspend (query: String, options: SearchOptions) -> SearchIterator?,
    private val mapLocator: (id: Int, locator: Locator) -> BookSearchResult? =
        ::defaultMapLocator,
    /** The chapter a match is listed under; Readium's own title by default. */
    private val sectionTitle: suspend (Locator) -> String? = { it.title },
    /** Matches listed before the search stops; a longer list is no use to a reader. */
    private val maxResults: Int = MAX_RESULTS,
) {

    /** Backwards-compatible constructor accepting a simple query-only factory. */
    constructor(
        scope: CoroutineScope,
        searchFactory: suspend (query: String) -> SearchIterator?
    ) : this(
        scope = scope,
        backgroundDispatcher = Dispatchers.IO,
        searchFactory = { query, _ -> searchFactory(query) },
        mapLocator = ::defaultMapLocator
    )

    private var job: Job? = null

    /** Guards cancelling a run against that same run publishing. */
    private val publishLock = Any()

    @Volatile
    private var locatorsById: Map<Int, Locator> = emptyMap()

    private val mutex = Mutex()

    private val _state = MutableStateFlow(BookSearchState())
    val state: StateFlow<BookSearchState> = _state.asStateFlow()

    /** Locator backing a result id, for navigation and highlighting. */
    fun locatorFor(resultId: Int): Locator? = locatorsById[resultId]

    /**
     * Starts a new search for [rawQuery] with [options], replacing any running search.
     * Blank queries reset the search instead.
     */
    fun start(rawQuery: String, options: SearchOptions = SearchOptions()) {
        scope.launch {
            mutex.withLock {
                stopCurrentSearch()

                val query = BookSearchQuery.normalize(rawQuery)
                if (query == null) {
                    clearState()
                    return@withLock
                }


                job = scope.launch {
                    runSearch(query, options)
                }
            }
        }
    }

    /** Cancels any running search and clears results. */
    fun reset() {
        scope.launch {
            mutex.withLock {
                stopCurrentSearch()
                clearState()
            }
        }
    }

    private suspend fun runSearch(query: String, options: SearchOptions) = withContext(backgroundDispatcher) {
        val runLocators = mutableMapOf<Int, Locator>()
        val results = mutableListOf<BookSearchResult>()

        publish(
            BookSearchState(
                query = query,
                options = options,
                status = BookSearchStatus.Searching,
                results = emptyList()
            )
        )

        val iterator = try {
            searchFactory(query, options)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            publishFailed(query, options, START_FAILED_MESSAGE)
            return@withContext
        }

        if (iterator == null) {
            publishFailed(query, options, UNSEARCHABLE_MESSAGE)
            return@withContext
        }

        try {
            drainResults(query, options, iterator, runLocators, results)
        } finally {
            iterator.close()
        }
    }

    private suspend fun drainResults(
        query: String,
        options: SearchOptions,
        iterator: SearchIterator,
        runLocators: MutableMap<Int, Locator>,
        results: MutableList<BookSearchResult>,
    ) {
        var nextId = 0
        var reachedLimit = false

        while (!reachedLimit) {
            val page = try {
                iterator.next()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                publishFailed(query, options, PARTLY_SEARCHED_MESSAGE, results, runLocators)
                return
            }

            // The matches found before a chapter that can't be read are still real, and the
            // reader can still open them, so they stay listed beside the message.
            if (page.failureOrNull() != null) {
                publishFailed(query, options, PARTLY_SEARCHED_MESSAGE, results, runLocators)
                return
            }

            val collection = page.getOrNull()
            if (collection == null) break

            for (locator in collection.locators) {
                if (options.chapterHref != null) {
                    val locHref = locator.href.toString().trimStart('/')
                    val targetHref = options.chapterHref.trimStart('/')
                    if (!locHref.equals(targetHref, ignoreCase = true) &&
                        !locHref.startsWith(targetHref, ignoreCase = true) &&
                        !targetHref.startsWith(locHref, ignoreCase = true)
                    ) {
                        continue
                    }
                }

                val titled = sectionTitle(locator).let { title ->
                    if (title == locator.title) locator else locator.copy(title = title)
                }
                val mapped = mapLocator(nextId, titled)
                if (mapped != null) {
                    // One match past the limit is what tells the reader the list was cut short.
                    if (results.size >= maxResults) {
                        reachedLimit = true
                        break
                    }
                    runLocators[nextId] = titled
                    results.add(mapped)
                    nextId++
                }
            }

            publish(
                BookSearchState(
                    query = query,
                    options = options,
                    status = BookSearchStatus.Searching,
                    results = results.toList()
                ),
                locators = runLocators.toMap()
            )
        }

        publish(
            BookSearchState(
                query = query,
                options = options,
                status = BookSearchStatus.Completed(results.size, reachedLimit),
                results = results.toList()
            )
        )
    }

    /**
     * Publishes [update], and [locators] with it when given. Throws if this run has been
     * replaced: the engine may not notice a cancellation, and a late page must not
     * overwrite the newer search.
     */
    private suspend fun publish(update: BookSearchState, locators: Map<Int, Locator>? = null) {
        val run = coroutineContext
        synchronized(publishLock) {
            run.ensureActive()
            if (locators != null) locatorsById = locators
            _state.value = update
        }
    }

    private suspend fun publishFailed(
        query: String,
        options: SearchOptions,
        message: String,
        results: List<BookSearchResult> = emptyList(),
        locators: Map<Int, Locator> = emptyMap()
    ) {
        publish(
            BookSearchState(
                query = query,
                options = options,
                status = BookSearchStatus.Failed(message),
                results = results.toList()
            ),
            locators = locators.toMap()
        )
    }

    private fun stopCurrentSearch() {
        synchronized(publishLock) { job?.cancel() }
        job = null
    }

    private fun clearState() {
        locatorsById = emptyMap()
        _state.value = BookSearchState(status = BookSearchStatus.Idle)
    }

    companion object {
        /** Most matches one search lists. */
        const val MAX_RESULTS = 500

        const val UNSEARCHABLE_MESSAGE = "This book can't be searched."
        const val START_FAILED_MESSAGE = "The search couldn't start. Try again."
        const val PARTLY_SEARCHED_MESSAGE = "Part of this book couldn't be searched, so some matches may be missing."

        private fun defaultMapLocator(id: Int, locator: Locator): BookSearchResult? {
            val json = try {
                locator.toJSON().toString()
            } catch (e: Exception) {
                null
            }
            val text = locator.text
            return BookSearchResultMapper.map(
                id = id,
                href = locator.href.toString(),
                title = locator.title,
                before = text?.before,
                match = text?.highlight,
                after = text?.after,
                locatorJson = json ?: return null
            )
        }
    }
}
