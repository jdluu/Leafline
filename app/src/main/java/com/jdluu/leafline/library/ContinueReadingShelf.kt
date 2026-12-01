package com.jdluu.leafline.library

/**
 * Decides what the Continue reading shelf above the library shows.
 *
 * The shelf is a shortcut back into books in progress, and every book on it also
 * appears in the list below. It earns that repeat only where it saves a scroll: on the
 * unfiltered library, outside selection, once the library is too long to see at a glance.
 */
object ContinueReadingShelf {
    /** Most books the shelf shows; the newest-read come first. */
    const val MAX_BOOKS = 6

    /** Below this many books the list already shows everything, so the shelf only repeats it. */
    const val MIN_LIBRARY_SIZE = 8

    /**
     * The books to show, or an empty list to hide the shelf.
     *
     * [recent] is newest-read first. [isPlainAllView] is false while a filter, tag,
     * collection, or search narrows the list, because the shelf would ignore that choice.
     * In selection mode a tile tap would open a book instead of selecting it.
     */
    fun visibleBooks(
        recent: List<LibraryBook>,
        librarySize: Int,
        isPlainAllView: Boolean,
        selectionMode: Boolean
    ): List<LibraryBook> {
        if (!isPlainAllView || selectionMode || librarySize < MIN_LIBRARY_SIZE) return emptyList()
        return recent
            .filter { it.readingStatus == ReadingStatus.READING && it.lastLocatorJson != null }
            .take(MAX_BOOKS)
    }
}
