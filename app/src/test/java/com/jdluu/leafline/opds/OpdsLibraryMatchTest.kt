package com.jdluu.leafline.opds

import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.opds.model.OpdsBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsLibraryMatchTest {

    private fun libraryBook(
        title: String,
        authors: List<String> = emptyList(),
        identifier: String? = null
    ) = LibraryBook(
        stableId = BookIdentity.from(identifier, "hash-$title"),
        title = title,
        authors = authors,
        filePath = "/books/$title.epub",
        fileHash = "hash-$title"
    )

    @Test
    fun `the same identifier matches even after the reader renamed the book`() {
        val library = listOf(libraryBook("My Moby", identifier = "urn:uuid:moby"))
        assertTrue(OpdsLibraryMatch.isInLibrary(OpdsBook(id = "urn:uuid:moby", title = "Moby Dick"), library))
    }

    @Test
    fun `the same title by a different author is not the reader's book`() {
        val library = listOf(libraryBook("Persuasion", listOf("Jane Austen")))
        val other = OpdsBook(id = "urn:x", title = "Persuasion", author = "Robert Cialdini")
        assertFalse(OpdsLibraryMatch.isInLibrary(other, library))
    }

    @Test
    fun `title and author match whether the catalog writes the name first or last`() {
        val library = listOf(libraryBook("Moby Dick", listOf("Herman Melville")))
        assertTrue(OpdsLibraryMatch.isInLibrary(OpdsBook(id = "1", title = "moby dick ", author = "Herman Melville"), library))
        assertTrue(OpdsLibraryMatch.isInLibrary(OpdsBook(id = "2", title = "Moby Dick", author = "Melville, Herman"), library))
    }

    @Test
    fun `a title matches alone when either side names no author`() {
        val library = listOf(libraryBook("Moby Dick", listOf("Herman Melville")), libraryBook("Recipes"))
        assertTrue(OpdsLibraryMatch.isInLibrary(OpdsBook(id = "1", title = "Moby Dick"), library))
        assertTrue(OpdsLibraryMatch.isInLibrary(OpdsBook(id = "2", title = "Recipes", author = "The Family"), library))
    }

    @Test
    fun `a different title is not in the library`() {
        val library = listOf(libraryBook("Moby Dick", listOf("Herman Melville")))
        assertFalse(OpdsLibraryMatch.isInLibrary(OpdsBook(id = "1", title = "War and Peace"), library))
    }

    @Test
    fun `the reader's copy is found by author when two books share a title`() {
        val cialdini = libraryBook("Persuasion", listOf("Robert Cialdini"))
        val austen = libraryBook("Persuasion", listOf("Jane Austen"))
        val entry = OpdsBook(id = "urn:x", title = "Persuasion", author = "Austen, Jane")
        assertEquals(austen, OpdsLibraryMatch.find(entry, listOf(cialdini, austen)))
    }

    @Test
    fun `a renamed book is still found by its identifier`() {
        val renamed = libraryBook("My Moby", identifier = "urn:uuid:moby")
        assertEquals(renamed, OpdsLibraryMatch.find(OpdsBook(id = "urn:uuid:moby", title = "Moby Dick"), listOf(renamed)))
    }
}
