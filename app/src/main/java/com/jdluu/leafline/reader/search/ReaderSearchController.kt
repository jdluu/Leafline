package com.jdluu.leafline.reader.search

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.publication.Locator

/**
 * Search in the open book: starting and clearing a search, opening a result, and
 * highlighting the matches on the page.
 *
 * @param onJump called with a result's place just before the reader goes there.
 * @param onResultHandled called after a result is opened, or with false when it could not be.
 */
class ReaderSearchController(
    private val scope: CoroutineScope,
    val searcher: BookSearcher,
    val history: SearchHistoryStore,
    private val navigatorProvider: () -> EpubNavigatorFragment?,
    private val onJump: (Locator) -> Unit,
    private val onResultHandled: (opened: Boolean) -> Unit
) {
    private val decorationPlanner = SearchDecorationPlanner()
    @Volatile
    private var activeResultId: Int? = null

    fun submit(rawQuery: String, options: SearchOptions = SearchOptions()) {
        activeResultId = null
        clearDecorations()
        searcher.start(rawQuery, options)
    }

    fun clear() {
        activeResultId = null
        clearDecorations()
        searcher.reset()
    }

    fun open(result: BookSearchResult) {
        val locator = searcher.locatorFor(result.id) ?: parseLocator(result.locatorJson)
        if (locator == null) {
            onResultHandled(false)
            return
        }
        onJump(locator)
        searcher.state.value.query?.let { history.recordQuery(it) }
        activeResultId = result.id
        applyDecorations()
        navigatorProvider()?.go(locator, false)
        onResultHandled(true)
    }

    /** Highlights the matches each time a search finishes. Runs until [scope] ends. */
    suspend fun decorateCompletedSearches() {
        searcher.state.collect { state ->
            if (state.status is BookSearchStatus.Completed) applyDecorations()
        }
    }

    private fun parseLocator(json: String): Locator? = try {
        Locator.fromJSON(JSONObject(json))
    } catch (e: Exception) {
        Log.w(TAG, "Could not parse search result locator", e)
        null
    }

    private fun applyDecorations() {
        val navigator = navigatorProvider() ?: return
        if (!navigator.supportsDecorationStyle(Decoration.Style.Highlight::class)) return
        scope.launch {
            try {
                val decorations = decorationPlanner
                    .planFor(state = searcher.state.value, activeResultId = activeResultId)
                    .mapNotNull { spec ->
                        val locator = searcher.locatorFor(spec.resultId) ?: return@mapNotNull null
                        Decoration(
                            id = "search-${spec.resultId}",
                            locator = locator,
                            style = Decoration.Style.Highlight(tint = spec.tint, isActive = spec.isActive)
                        )
                    }
                navigator.applyDecorations(decorations, DECORATION_GROUP)
            } catch (e: Exception) {
                Log.w(TAG, "Could not apply search decorations", e)
            }
        }
    }

    private fun clearDecorations() {
        val navigator = navigatorProvider() ?: return
        if (!navigator.supportsDecorationStyle(Decoration.Style.Highlight::class)) return
        scope.launch {
            try {
                navigator.applyDecorations(emptyList(), DECORATION_GROUP)
            } catch (e: Exception) {
                Log.w(TAG, "Could not clear search decorations", e)
            }
        }
    }

    private companion object {
        const val TAG = "ReaderSearch"
        const val DECORATION_GROUP = "leafline-search"
    }
}
