package com.jdluu.leafline.library.data

import com.jdluu.leafline.library.LibraryBook
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryRepositoryTest {

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `addBook stores book and returns id`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book = LibraryBook(
            stableId = "test-id",
            title = "Test Book",
            authors = listOf("Jane Austen"),
            language = "en",
            description = "A test book",
            publisher = "Test Pub",
            publishedAtEpochMillis = 1000L,
            filePath = "/books/test.epub",
            fileHash = "hash123",
            addedAtEpochMillis = 2000L,
            pageCount = 100
        )

        val id = repository.addBook(book)

        assertTrue(id >= 0)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getBookByStableId retrieves book`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book = LibraryBook(
            stableId = "stable-id-1",
            title = "Book One",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/book1.epub",
            fileHash = "hash1",
            addedAtEpochMillis = 1000L,
            pageCount = 50
        )
        repository.addBook(book)

        val result = repository.getBookByStableId("stable-id-1")

        assertNotNull(result)
        assertEquals("Book One", result?.title)
        assertEquals("stable-id-1", result?.stableId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getBookByStableId returns null for non-existent id`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val result = repository.getBookByStableId("non-existent-id")
        assertNull(result)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getAllBooks returns all books ordered by addedAt descending`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book1 = LibraryBook(
            stableId = "id1",
            title = "Book 1",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/book1.epub",
            fileHash = "hash1",
            addedAtEpochMillis = 1000L,
            pageCount = null
        )
        val book2 = LibraryBook(
            stableId = "id2",
            title = "Book 2",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/book2.epub",
            fileHash = "hash2",
            addedAtEpochMillis = 3000L,
            pageCount = null
        )
        val book3 = LibraryBook(
            stableId = "id3",
            title = "Book 3",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/book3.epub",
            fileHash = "hash3",
            addedAtEpochMillis = 2000L,
            pageCount = null
        )

        repository.addBook(book1)
        repository.addBook(book2)
        repository.addBook(book3)

        val books = repository.getAllBooks().first()

        assertEquals(3, books.size)
        assertEquals("Book 2", books[0].title)
        assertEquals("Book 3", books[1].title)
        assertEquals("Book 1", books[2].title)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getAllBooks returns empty list initially`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val books = repository.getAllBooks().first()
        assertTrue(books.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `updateBook modifies existing book`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book = LibraryBook(
            stableId = "update-id",
            title = "Original Title",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/update.epub",
            fileHash = "hash-update",
            addedAtEpochMillis = 1000L,
            pageCount = 50
        )
        repository.addBook(book)

        val updatedBook = book.copy(title = "Updated Title")
        repository.updateBook(updatedBook)

        val result = repository.getBookByStableId("update-id")
        assertEquals("Updated Title", result?.title)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `deleteBook removes book from database`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book = LibraryBook(
            stableId = "delete-id",
            title = "Book to Delete",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/delete.epub",
            fileHash = "hash-delete",
            addedAtEpochMillis = 1000L,
            pageCount = 50
        )
        repository.addBook(book)

        repository.deleteBook("delete-id")

        val result = repository.getBookByStableId("delete-id")
        assertNull(result)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getBookByFileHash retrieves book`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book = LibraryBook(
            stableId = "hash-id",
            title = "Hash Book",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/hash.epub",
            fileHash = "unique-file-hash",
            addedAtEpochMillis = 1000L,
            pageCount = null
        )
        repository.addBook(book)

        val result = repository.getBookByFileHash("unique-file-hash")

        assertNotNull(result)
        assertEquals("Hash Book", result?.title)
        assertEquals("unique-file-hash", result?.fileHash)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `addBook with same stableId replaces existing book`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book1 = LibraryBook(
            stableId = "replace-id",
            title = "Original",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/original.epub",
            fileHash = "hash-original",
            addedAtEpochMillis = 1000L,
            pageCount = 50
        )
        repository.addBook(book1)

        val book2 = LibraryBook(
            stableId = "replace-id",
            title = "Replaced",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/replaced.epub",
            fileHash = "hash-replaced",
            addedAtEpochMillis = 2000L,
            pageCount = 100
        )
        repository.addBook(book2)

        val books = repository.getAllBooks().first()
        assertEquals(1, books.size)
        assertEquals("Replaced", books[0].title)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `addBook returns incrementing unique ids`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book1 = LibraryBook(
            stableId = "id1",
            title = "Book 1",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/book1.epub",
            fileHash = "hash1",
            addedAtEpochMillis = 1000L,
            pageCount = null
        )
        val book2 = LibraryBook(
            stableId = "id2",
            title = "Book 2",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/book2.epub",
            fileHash = "hash2",
            addedAtEpochMillis = 2000L,
            pageCount = null
        )
        val book3 = LibraryBook(
            stableId = "id3",
            title = "Book 3",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/book3.epub",
            fileHash = "hash3",
            addedAtEpochMillis = 3000L,
            pageCount = null
        )

        val id1 = repository.addBook(book1)
        val id2 = repository.addBook(book2)
        val id3 = repository.addBook(book3)

        assertTrue(id1 >= 0)
        assertEquals(id1 + 1, id2)
        assertEquals(id2 + 1, id3)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getAllBooks emits updated list on insert`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val booksBefore = repository.getAllBooks().first()
        assertTrue(booksBefore.isEmpty())

        val book = LibraryBook(
            stableId = "new-id",
            title = "New Book",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/new.epub",
            fileHash = "hash-new",
            addedAtEpochMillis = 1000L,
            pageCount = null
        )
        repository.addBook(book)

        val booksAfter = repository.getAllBooks().first()
        assertEquals(1, booksAfter.size)
        assertEquals("New Book", booksAfter[0].title)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getAllBooks emits updated list on delete`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book = LibraryBook(
            stableId = "to-delete",
            title = "To Delete",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/delete.epub",
            fileHash = "hash-delete",
            addedAtEpochMillis = 1000L,
            pageCount = null
        )
        repository.addBook(book)
        assertEquals(1, repository.getAllBooks().first().size)

        repository.deleteBook("to-delete")

        val booksAfter = repository.getAllBooks().first()
        assertTrue(booksAfter.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getAllBooks emits updated list on update`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book = LibraryBook(
            stableId = "update-test",
            title = "Original Title",
            authors = emptyList(),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/update.epub",
            fileHash = "hash-update",
            addedAtEpochMillis = 1000L,
            pageCount = null
        )
        repository.addBook(book)

        val updatedBook = book.copy(title = "Updated Title")
        repository.updateBook(updatedBook)

        val books = repository.getAllBooks().first()
        assertEquals(1, books.size)
        assertEquals("Updated Title", books[0].title)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `searchBooks matches books by author`() = runTest {
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource())

        val book1 = LibraryBook(
            stableId = "book-1",
            title = "Book 1",
            authors = listOf("William Gibson"),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/b1.epub",
            fileHash = "h1",
            addedAtEpochMillis = 1000L,
            pageCount = 50
        )
        val book2 = LibraryBook(
            stableId = "book-2",
            title = "Book 2",
            authors = listOf("Author B"),
            language = null,
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = "/books/b2.epub",
            fileHash = "h2",
            addedAtEpochMillis = 2000L,
            pageCount = 50
        )
        repository.addBook(book1)
        repository.addBook(book2)

        val results = repository.searchBooks("gibson").first()
        assertEquals(1, results.size)
        assertEquals("book-1", results[0].stableId)
    }
}
