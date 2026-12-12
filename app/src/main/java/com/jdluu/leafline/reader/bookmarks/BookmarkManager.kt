package com.jdluu.leafline.reader.bookmarks

import android.util.Log
import com.jdluu.leafline.R
import com.jdluu.leafline.library.data.Bookmark
import com.jdluu.leafline.library.data.BookmarkRepository
import com.jdluu.leafline.library.data.BookmarkToggleResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.readium.r2.shared.publication.Locator

/**
 * Manages bookmark CRUD operations for the reader.
 *
 * Does not own Android lifecycle — callers pass a [CoroutineScope] and
 * the navigator/state lambdas so this class stays testable.
 */
class BookmarkManager(
    private val scope: CoroutineScope,
    private val repository: BookmarkRepository,
    private val navigatorLocator: () -> String?,
    private val navigatorProvider: () -> org.readium.r2.navigator.epub.EpubNavigatorFragment?,
    /** The bookmark's place in this copy of the book, or null when it has none. */
    private val placeInBook: suspend (Locator) -> Locator? = { it },
    private val onBookmarkToggled: (messageRes: Int) -> Unit = {},
    private val onSheetClosed: () -> Unit = {},
) {

    fun toggle(bookStableId: String?, label: String? = null) {
        val stableId = bookStableId ?: return
        val locatorJson = navigatorLocator() ?: return
        scope.launch {
            try {
                val result = repository.toggleBookmark(
                    bookId = stableId,
                    locatorJson = locatorJson,
                    label = label?.takeIf { it.isNotBlank() }
                )
                onBookmarkToggled(
                    when (result) {
                        is BookmarkToggleResult.Added -> R.string.bookmark_added
                        is BookmarkToggleResult.Removed -> R.string.bookmark_removed
                    }
                )
            } catch (e: Exception) {
                Log.w(TAG, "Could not toggle bookmark", e)
            }
        }
    }

    fun delete(bookmark: Bookmark) {
        scope.launch {
            try {
                repository.removeBookmark(bookmark.id)
            } catch (e: Exception) {
                Log.w(TAG, "Could not delete bookmark", e)
            }
        }
    }

    fun navigateTo(bookmark: Bookmark) {
        val locator = try {
            Locator.fromJSON(
                org.json.JSONObject(bookmark.locatorJson)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not parse bookmark locator", e)
            null
        } ?: return
        scope.launch {
            val target = placeInBook(locator)
            if (target == null) {
                onBookmarkToggled(R.string.bookmark_open_failed)
                return@launch
            }
            navigatorProvider()?.go(target, false)
            onSheetClosed()
        }
    }

    companion object {
        private const val TAG = "BookmarkManager"
    }
}