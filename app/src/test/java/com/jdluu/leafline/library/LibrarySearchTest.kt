package com.jdluu.leafline.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySearchTest {

    private fun book(title: String, authors: List<String> = emptyList(), series: String? = null) = LibraryBook(
        stableId = "hash:$title",
        title = title,
        authors = authors,
        filePath = "/books/$title.epub",
        fileHash = "hash-$title",
        series = series
    )

    @Test
    fun `accents are ignored both ways`() {
        assertTrue(LibrarySearch.matches(book("Jane Eyre", listOf("Charlotte Brontë")), "bronte"))
        assertTrue(LibrarySearch.matches(book("Les Misérables"), "MISÉRABLES"))
        assertTrue(LibrarySearch.matches(book("Les Miserables"), "misérables"))
    }

    @Test
    fun `case is ignored beyond ascii`() {
        assertTrue(LibrarySearch.matches(book("ÉMILE"), "émile"))
        assertTrue(LibrarySearch.matches(book("Анна Каренина"), "анна"))
    }

    @Test
    fun `title author and series are searched`() {
        val discworld = book("Guards! Guards!", listOf("Terry Pratchett"), series = "Discworld")
        assertTrue(LibrarySearch.matches(discworld, "guards"))
        assertTrue(LibrarySearch.matches(discworld, "pratchett"))
        assertTrue(LibrarySearch.matches(discworld, "discworld"))
        assertFalse(LibrarySearch.matches(discworld, "tolkien"))
    }

    @Test
    fun `wildcard characters match literally`() {
        assertTrue(LibrarySearch.matches(book("100% Pure"), "100%"))
        assertFalse(LibrarySearch.matches(book("1000 Pure"), "100%"))
        assertFalse(LibrarySearch.matches(book("snake_case"), "snake case"))
    }
}
