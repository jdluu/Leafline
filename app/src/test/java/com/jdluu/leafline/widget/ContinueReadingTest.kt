package com.jdluu.leafline.widget

import com.jdluu.leafline.library.LibraryBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContinueReadingTest {

    @Test
    fun `no book in progress shows the empty widget`() {
        assertNull(ContinueReading.from(null))
    }

    @Test
    fun `a book without a file is not offered`() {
        assertNull(ContinueReading.from(LibraryBook(stableId = "a", title = "A", filePath = "")))
    }

    @Test
    fun `the book shows its title, authors, and rounded percent read`() {
        val book = LibraryBook(
            stableId = "a",
            title = "Frankenstein",
            authors = listOf("Mary Shelley", "Editor"),
            filePath = "/books/f.epub",
            coverPath = "/covers/f.png",
            lastLocatorJson = """{"href":"c.xhtml","type":"application/xhtml+xml","locations":{"totalProgression":0.426}}"""
        )

        assertEquals(
            ContinueReading("Frankenstein", "Mary Shelley, Editor", 43, "/covers/f.png", "/books/f.epub"),
            ContinueReading.from(book)
        )
    }

    @Test
    fun `a position without progress leaves the percent out`() {
        val book = LibraryBook(stableId = "a", title = "A", filePath = "/a.epub", lastLocatorJson = "{}")

        assertNull(ContinueReading.from(book)!!.percentRead)
    }
}
