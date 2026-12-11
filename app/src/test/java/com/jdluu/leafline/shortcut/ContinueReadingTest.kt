package com.jdluu.leafline.shortcut

import com.jdluu.leafline.library.LibraryBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContinueReadingTest {

    @Test
    fun `no book in progress offers no shortcut`() {
        assertNull(ContinueReading.from(null))
    }

    @Test
    fun `a book without a file is not offered`() {
        assertNull(ContinueReading.from(LibraryBook(stableId = "a", title = "A", filePath = "")))
    }

    @Test
    fun `the shortcut names the book and opens its file`() {
        val book = LibraryBook(stableId = "a", title = "Frankenstein", filePath = "/books/f.epub")

        assertEquals(ContinueReading("Frankenstein", "/books/f.epub"), ContinueReading.from(book))
    }
}
