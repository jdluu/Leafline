package com.jdluu.leafline.reader

import com.jdluu.leafline.export.BookExportData
import com.jdluu.leafline.library.data.Annotation
import com.jdluu.leafline.library.data.Bookmark
import com.jdluu.leafline.reader.font.CustomFont
import com.jdluu.leafline.reader.footnotes.FootnoteContent
import com.jdluu.leafline.reader.ui.SyncConflictState
import com.jdluu.leafline.reader.ui.matchesChapter
import com.jdluu.leafline.reader.ui.resolveActiveTocIndex
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator

/**
 * Derived chapter navigation state used by the reader scrubber and chapter-skip buttons.
 */
data class ChapterNavigationState(
    val chapterItems: List<Link> = emptyList(),
    val currentChapterIndex: Int = -1,
    /** Where the chapter buttons go, or null when there is no chapter that way. */
    val previousChapterIndex: Int? = null,
    val nextChapterIndex: Int? = null
) {
    val canSkipPrevious: Boolean get() = previousChapterIndex != null
    val canSkipNext: Boolean get() = nextChapterIndex != null
}

/**
 * Immutable UI state for [com.jdluu.leafline.ReaderActivity].
 */
data class ReaderUiState(
    val isLoadingPublication: Boolean = true,
    val bookStableId: String? = null,
    val bookTitle: String = "",
    val bookAuthor: String? = null,
    val currentChapterTitle: String? = null,
    val tocLinks: List<Pair<Link, Int>> = emptyList(),
    val readingOrder: List<Link> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val annotations: List<Annotation> = emptyList(),
    val currentLocation: Locator? = null,
    val currentLocatorJson: String? = null,
    /** Contents anchor the visible page has reached, in files that hold several chapters. */
    val activeTocFragment: String? = null,
    /** The contents entry last opened from the contents or the chapter buttons. */
    val chosenTocHref: String? = null,
    val toolbarVisible: Boolean = false,
    /** True when the open book reads right to left, as the navigator resolved it. */
    val bookIsRightToLeft: Boolean = false,
    val isDrawerOpen: Boolean = false,
    val settingsSheetVisible: Boolean = false,
    val highlightTintSheetVisible: Boolean = false,
    val searchSheetVisible: Boolean = false,
    val exportSheetVisible: Boolean = false,
    val exportSheetData: BookExportData? = null,
    val activeFootnote: FootnoteContent? = null,
    val syncConflict: SyncConflictState? = null,
    val pageAnnouncement: String? = null,
    val customFonts: List<CustomFont> = emptyList()
) {
    /**
     * True when the Compose overlay must intercept touch events instead of
     * passing them through to Readium's EPUB viewport.
     */
    val isOverlayInteractive: Boolean
        get() = isLoadingPublication ||
            toolbarVisible ||
            settingsSheetVisible ||
            exportSheetVisible ||
            searchSheetVisible ||
            highlightTintSheetVisible ||
            syncConflict != null ||
            isDrawerOpen

    /** System bars go away only while the page has the screen to itself. */
    fun hidesSystemBars(fullScreen: Boolean): Boolean =
        fullScreen && !isOverlayInteractive && activeFootnote == null

    val currentChapterHref: String?
        get() = currentLocation?.href?.toString()

    fun resolveLoadingTitle(fallbackTitle: String?): String? =
        bookTitle.takeUnless { it.isBlank() || it == "Reading" } ?: fallbackTitle

    private fun tocIndexFor(items: List<Link>): Int = resolveActiveTocIndex(
        items.map { it.href.toString() to it.title },
        currentChapterHref,
        currentLocation?.title,
        activeTocFragment
    )

    fun resolveCurrentChapterTitle(): String? {
        val reached = activeTocFragment?.takeIf { it.isNotEmpty() }?.let {
            tocLinks.getOrNull(tocIndexFor(tocLinks.map { (link, _) -> link }))?.first?.title
        }
        return reached
            ?: currentLocation?.title
            ?: tocLinks.firstOrNull { (link, depth) ->
                depth == 0 && link.href.toString() == currentChapterHref
            }?.first?.title
    }

    fun resolveChapterNavigation(): ChapterNavigationState {
        val items = if (tocLinks.isNotEmpty()) tocLinks.map { it.first } else readingOrder
        val index = tocIndexFor(items)
        if (index >= 0) {
            return ChapterNavigationState(
                chapterItems = items,
                currentChapterIndex = index,
                previousChapterIndex = (index - 1).takeIf { it >= 0 },
                nextChapterIndex = (index + 1).takeIf { it < items.size }
            )
        }
        // A page the contents leave out, such as the cover: go by its place in the book.
        val here = filePosition(currentChapterHref)
        if (here < 0) return ChapterNavigationState(chapterItems = items)
        val positions = items.map { filePosition(it.href.toString()) }
        return ChapterNavigationState(
            chapterItems = items,
            previousChapterIndex = positions.indexOfLast { it in 0 until here }.takeIf { it >= 0 },
            nextChapterIndex = positions.indexOfFirst { it > here }.takeIf { it >= 0 }
        )
    }

    private fun filePosition(href: String?): Int =
        readingOrder.indexOfFirst { matchesChapter(it.href.toString(), href) }
}
