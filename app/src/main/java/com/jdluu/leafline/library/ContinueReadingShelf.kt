package com.jdluu.leafline.library

object ContinueReadingShelf {
    const val MAX_BOOKS = 6

    const val MIN_LIBRARY_SIZE = 8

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
