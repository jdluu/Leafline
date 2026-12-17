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

data class ChapterNavigationState(
    val chapterItems: List<Link> = emptyList(),
    val currentChapterIndex: Int = -1,
    val previousChapterIndex: Int? = null,
    val nextChapterIndex: Int? = null
) {
    val canSkipPrevious: Boolean get() = previousChapterIndex != null
    val canSkipNext: Boolean get() = nextChapterIndex != null
}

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
    val activeTocFragment: String? = null,
    val chosenTocHref: String? = null,
    val toolbarVisible: Boolean = false,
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
    val isOverlayInteractive: Boolean
        get() = isLoadingPublication ||
            toolbarVisible ||
            settingsSheetVisible ||
            exportSheetVisible ||
            searchSheetVisible ||
            highlightTintSheetVisible ||
            syncConflict != null ||
            isDrawerOpen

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
