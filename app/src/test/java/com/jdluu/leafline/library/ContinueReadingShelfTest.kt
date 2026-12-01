package com.jdluu.leafline.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinueReadingShelfTest {

    private fun book(id: String, status: ReadingStatus = ReadingStatus.READING) = LibraryBook(
        stableId = id,
        title = id,
        readingStatus = status,
        lastLocatorJson = "{}"
    )

    private fun shelf(
        recent: List<LibraryBook>,
        librarySize: Int = 20,
        isPlainAllView: Boolean = true,
        selectionMode: Boolean = false
    ) = ContinueReadingShelf.visibleBooks(recent, librarySize, isPlainAllView, selectionMode).map { it.stableId }

    @Test
    fun finishedAndUnreadBooksAreLeftOff() {
        val recent = listOf(
            book("done", ReadingStatus.FINISHED),
            book("now"),
            book("reset", ReadingStatus.UNREAD)
        )

        assertEquals(listOf("now"), shelf(recent))
    }

    @Test
    fun shelfKeepsOrderAndStopsAtTheCap() {
        val recent = (1..9).map { book("b$it") }

        assertEquals((1..ContinueReadingShelf.MAX_BOOKS).map { "b$it" }, shelf(recent))
    }

    @Test
    fun aFilterSearchOrCollectionHidesTheShelf() {
        assertTrue(shelf(listOf(book("now")), isPlainAllView = false).isEmpty())
    }

    @Test
    fun selectionModeHidesTheShelf() {
        assertTrue(shelf(listOf(book("now")), selectionMode = true).isEmpty())
    }

    @Test
    fun aLibraryThatFitsOnOneScreenHasNoShelf() {
        val small = ContinueReadingShelf.MIN_LIBRARY_SIZE - 1

        assertTrue(shelf(listOf(book("now")), librarySize = small).isEmpty())
        assertEquals(listOf("now"), shelf(listOf(book("now")), librarySize = ContinueReadingShelf.MIN_LIBRARY_SIZE))
    }
}
