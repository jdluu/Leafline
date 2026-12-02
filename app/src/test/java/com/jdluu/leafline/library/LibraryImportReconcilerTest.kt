package com.jdluu.leafline.library

import com.jdluu.leafline.library.data.InMemoryBookDataSource
import com.jdluu.leafline.library.data.LibraryRepositoryImpl
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryImportReconcilerTest {

    private val repository = LibraryRepositoryImpl(InMemoryBookDataSource())
    private val deleted = mutableListOf<String>()
    private val reconciler = LibraryImportReconciler(
        repository,
        fileExists = { it !in deleted }
    ) { deleted += it }

    private fun imported(
        identifier: String?,
        hash: String,
        path: String,
        koreaderHash: String = "ko-$hash"
    ) = LibraryBook(
        stableId = BookIdentity.from(identifier, hash),
        title = "Persuasion",
        filePath = path,
        fileHash = hash,
        koreaderHash = koreaderHash
    )

    @Test
    fun newBookIsAdded() = runTest {
        reconciler.addOrReconcile(imported("urn:a", "h1", "/files/a.epub"))

        assertEquals(1, repository.getAllBooks().first().size)
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun redownloadOfSameBytesKeepsReadingState() = runTest {
        val original = imported("urn:a", "h1", "/files/a.epub")
        repository.addBook(
            original.copy(
                lastLocatorJson = "{\"href\":\"ch3\"}",
                lastReadAtEpochMillis = 42L,
                readingStatus = ReadingStatus.READING,
                rating = 4,
                tags = listOf("austen"),
                series = "Novels"
            )
        )

        val stored = reconciler.addOrReconcile(imported("urn:a", "h1", "/files/a_1700000000.epub"))

        assertEquals(original.stableId, stored.stableId)
        assertEquals("{\"href\":\"ch3\"}", stored.lastLocatorJson)
        assertEquals(ReadingStatus.READING, stored.readingStatus)
        assertEquals(4, stored.rating)
        assertEquals(listOf("austen"), stored.tags)
        assertEquals("Novels", stored.series)
        assertEquals("/files/a_1700000000.epub", stored.filePath)
        assertEquals(1, repository.getAllBooks().first().size)
        assertEquals(listOf("/files/a.epub"), deleted)
    }

    @Test
    fun otherFileOfSamePublicationRepointsAndUpdatesKoreaderHash() = runTest {
        val original = imported("urn:a", "h1", "/files/a.epub", koreaderHash = "ko-old")
        repository.addBook(original.copy(lastLocatorJson = "{}", readingStatus = ReadingStatus.READING))

        val stored = reconciler.addOrReconcile(imported("urn:a", "h2", "/files/a-v2.epub", koreaderHash = "ko-new"))

        assertEquals(original.stableId, stored.stableId)
        assertEquals("h2", stored.fileHash)
        assertEquals("ko-new", stored.koreaderHash)
        assertEquals(ReadingStatus.READING, stored.readingStatus)
        assertEquals(1, repository.getAllBooks().first().size)
        assertEquals(listOf("/files/a.epub"), deleted)
    }

    @Test
    fun reimportKeepsDetailsTheReaderEdited() = runTest {
        repository.addBook(
            imported("urn:a", "h1", "/files/a.epub").copy(title = "My title", authors = listOf("Me"), tags = listOf("t"))
        )

        reconciler.addOrReconcile(imported("urn:a", "h1", "/files/b.epub"))
        val stored = reconciler.addOrReconcile(imported("urn:a", "h2", "/files/c.epub"))

        assertEquals("My title", stored.title)
        assertEquals(listOf("Me"), stored.authors)
        assertEquals(listOf("t"), stored.tags)
    }

    @Test
    fun twoEditionsStagedTogetherLeaveTheRecordOnAFileThatExists() = runTest {
        repository.addBook(imported("urn:a", "h2", "/files/p2.epub"))

        // Staging reused p2 for the second edition before the first one released it.
        reconciler.addOrReconcile(imported("urn:a", "h1", "/files/p1.epub"))
        reconciler.addOrReconcile(imported("urn:a", "h2", "/files/p2.epub"))

        val stored = repository.getAllBooks().first().single()
        assertTrue("${stored.filePath} was deleted", stored.filePath !in deleted)
    }

    @Test
    fun reimportingTheSameFileDeletesNothing() = runTest {
        repository.addBook(imported("urn:a", "h1", "/files/a.epub"))

        reconciler.addOrReconcile(imported("urn:a", "h1", "/files/a.epub"))

        assertTrue(deleted.isEmpty())
    }

    @Test
    fun booksWithoutIdentifierAreNotMergedByTitle() = runTest {
        reconciler.addOrReconcile(imported(null, "h1", "/files/a.epub"))
        reconciler.addOrReconcile(imported(null, "h2", "/files/b.epub"))

        assertEquals(2, repository.getAllBooks().first().size)
    }

    @Test
    fun concurrentImportsOfOneBookCreateOneRow() = runTest {
        (1..5).map { n ->
            async { reconciler.addOrReconcile(imported("urn:a", "h1", "/files/a-$n.epub")) }
        }.awaitAll()

        assertEquals(1, repository.getAllBooks().first().size)
    }
}
