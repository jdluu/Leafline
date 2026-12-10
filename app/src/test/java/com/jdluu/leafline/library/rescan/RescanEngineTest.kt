package com.jdluu.leafline.library.rescan

import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.library.SafStageResult
import com.jdluu.leafline.library.StageFailure
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RescanEngineTest {

    @Test
    fun `unseen file is added and persists`() = runBlocking {
        val added = mutableListOf<LibraryBook>()
        val updated = mutableListOf<LibraryBook>()
        val engine = engine(
            loadExisting = { null },
            persistAdded = { added += it },
            persistUpdated = { updated += it }
        )

        val counts = engine.reconcile(
            listOf(ScannedFile.Imported(book("b1", fileHash = "hash-a")))
        )

        assertEquals(RescanCounts(added = 1), counts)
        assertEquals(1, added.size)
        assertEquals(emptyList<LibraryBook>(), updated)
    }

    @Test
    fun `same content at a different path preserves the existing path and is skipped`() = runBlocking {
        val added = mutableListOf<LibraryBook>()
        val updated = mutableListOf<LibraryBook>()
        val existing = book(
            stableId = "legacy-id",
            filePath = "/old/b.epub",
            fileHash = "hash-a",
            lastLocatorJson = "{locator}",
            readingStatus = ReadingStatus.READING
        )
        val engine = engine(
            loadExisting = { if (it == "hash-a") existing else null },
            persistAdded = { added += it },
            persistUpdated = { updated += it }
        )

        // Identical content hash surfaced under a different display name/path.
        // Importing the same document yields the same title; only the resolved
        // target path differs, which must not retarget the existing record.
        val imported = book("b1", filePath = "/new/b.epub", fileHash = "hash-a")
            .copy(title = existing.title)
        val counts = engine.reconcile(listOf(ScannedFile.Imported(imported)))

        assertEquals(RescanCounts(skipped = 1), counts)
        assertEquals(emptyList<LibraryBook>(), added)
        assertEquals("existing path must not be retargeted by unchanged content", "/old/b.epub", existing.filePath)
        assertEquals(emptyList<LibraryBook>(), updated)
    }

    @Test
    fun `identical existing and merged content is skipped`() = runBlocking {
        var persisted = 0
        val existing = book("b1", filePath = "/b.epub", fileHash = "hash-a")
        val engine = engine(
            loadExisting = { existing },
            persistAdded = { persisted++ },
            persistUpdated = { persisted++ }
        )

        val counts = engine.reconcile(listOf(ScannedFile.Imported(existing)))

        assertEquals(RescanCounts(skipped = 1), counts)
        assertEquals(0, persisted)
    }

    @Test
    fun `an unchanged file never overwrites details the reader edited`() = runBlocking {
        val updated = mutableListOf<LibraryBook>()
        val existing = book("b1", fileHash = "hash-a").copy(title = "My title", series = null)
        val engine = engine(
            loadExisting = { existing },
            persistAdded = {},
            persistUpdated = { updated += it }
        )

        val imported = book("b1", fileHash = "hash-a").copy(title = "File title", series = "File series")
        val counts = engine.reconcile(listOf(ScannedFile.Imported(imported)))

        assertEquals(RescanCounts(skipped = 1), counts)
        assertEquals(emptyList<LibraryBook>(), updated)
    }

    @Test
    fun `a replaced file keeps edits and rating and releases the old copy`() = runBlocking {
        val updated = mutableListOf<LibraryBook>()
        val released = mutableListOf<String>()
        val prior = book("identifier:urn:a:hash:h1", filePath = "/files/a.epub", fileHash = "h1")
            .copy(title = "My title", rating = 5, koreaderHash = "ko-1")
        val engine = RescanEngine(
            loadExisting = { null },
            persistAdded = {},
            persistUpdated = { updated += it },
            lookupByPublication = { prior },
            releaseFile = { released += it }
        )

        engine.reconcile(
            listOf(
                ScannedFile.Imported(
                    book("identifier:urn:a:hash:h2", filePath = "/files/a-2.epub", fileHash = "h2")
                        .copy(koreaderHash = "ko-2", publisher = "Press")
                )
            )
        )

        val kept = updated.single()
        assertEquals("My title", kept.title)
        assertEquals(5, kept.rating)
        assertEquals("Press", kept.publisher)
        assertEquals("ko-2", kept.koreaderHash)
        assertEquals("/files/a-2.epub", kept.filePath)
        assertEquals(listOf("/files/a.epub"), released)
    }

    @Test
    fun `a second edition beside the book's own file does not take it over`() = runBlocking {
        val updated = mutableListOf<LibraryBook>()
        val released = mutableListOf<String>()
        val prior = book("identifier:urn:a:hash:h1", filePath = "/files/a.epub", fileHash = "h1")
        val engine = RescanEngine(
            loadExisting = { prior.takeIf { _ -> it == "h1" } },
            persistAdded = {},
            persistUpdated = { updated += it },
            lookupByPublication = { prior },
            releaseFile = { released += it }
        )

        val counts = engine.reconcile(
            listOf(
                ScannedFile.Imported(book("identifier:urn:a:hash:h2", filePath = "/files/a-2.epub", fileHash = "h2")),
                ScannedFile.Imported(prior)
            )
        )

        assertEquals(RescanCounts(skipped = 2), counts)
        assertEquals(emptyList<LibraryBook>(), updated)
        assertEquals(listOf("/files/a-2.epub"), released)
    }

    @Test
    fun `a record whose file is missing is repaired by a rescan`() = runBlocking {
        val updated = mutableListOf<LibraryBook>()
        val existing = book("b1", filePath = "/gone.epub", fileHash = "hash-a")
        val engine = RescanEngine(
            loadExisting = { existing },
            persistAdded = {},
            persistUpdated = { updated += it },
            fileExists = { it != "/gone.epub" }
        )

        engine.reconcile(listOf(ScannedFile.Imported(existing.copy(filePath = "/new.epub"))))

        assertEquals("/new.epub", updated.single().filePath)
    }

    @Test
    fun `continues after a failed file and names each one with its reason`() = runBlocking {
        val added = mutableListOf<LibraryBook>()
        val engine = engine(
            loadExisting = { throw IllegalStateException("lookup blowup") },
            persistAdded = { added += it }
        )

        val counts = engine.reconcile(
            listOf(
                ScannedFile.Imported(book("good", fileHash = "good")),
                ScannedFile.Failed(SafStageResult.Failed("locked.epub", StageFailure.DRM_PROTECTED)),
                ScannedFile.Imported(book("after", fileHash = "after"))
            )
        )

        assertEquals(3, counts.failedFiles)
        assertEquals(0, counts.added)
        assertEquals(
            listOf(
                SafStageResult.Failed("good.epub", StageFailure.SAVE_FAILED),
                SafStageResult.Failed("locked.epub", StageFailure.DRM_PROTECTED),
                SafStageResult.Failed("after.epub", StageFailure.SAVE_FAILED)
            ),
            counts.failures
        )
        assertEquals(emptyList<LibraryBook>(), added)
    }

    @Test
    fun `a cancelled rescan stops instead of counting the rest as failed`() {
        val looked = mutableListOf<String>()
        val engine = engine(
            loadExisting = {
                looked += it
                throw CancellationException("screen closed")
            },
            persistAdded = {}
        )

        val thrown = runCatching {
            runBlocking {
                engine.reconcile(
                    listOf(
                        ScannedFile.Imported(book("a", fileHash = "a")),
                        ScannedFile.Imported(book("b", fileHash = "b"))
                    )
                )
            }
        }.exceptionOrNull()

        assertEquals(true, thrown is CancellationException)
        assertEquals(listOf("a"), looked)
    }

    @Test
    fun `does not stop after a persistence failure`() = runBlocking {
        val added = mutableListOf<LibraryBook>()
        var persistCalls = 0
        val engine = engine(
            loadExisting = { null },
            persistAdded = {
                persistCalls++
                if (it.fileHash == "bad") throw IllegalStateException("persist fail")
                added += it
            },
            persistUpdated = {}
        )

        val counts = engine.reconcile(
            listOf(
                ScannedFile.Imported(book("a", fileHash = "bad")),
                ScannedFile.Imported(book("b", fileHash = "ok"))
            )
        )

        assertEquals(2, persistCalls)
        assertEquals(
            RescanCounts(
                added = 1,
                failedFiles = 1,
                failures = listOf(SafStageResult.Failed("a.epub", StageFailure.SAVE_FAILED))
            ),
            counts
        )
        assertEquals(listOf("b"), added.map { it.stableId })
    }

    @Test
    fun `changed content is added, not skipped, and keeps the old record coherent`() = runBlocking {
        val filesDir = File("/data/files")
        val oldPath = File(filesDir, "book.epub")
        val existing = book("legacy", filePath = oldPath.absolutePath, fileHash = "old-hash")
        val added = mutableListOf<LibraryBook>()
        val engine = engine(
            loadExisting = { if (it == "new-hash") null else throw AssertionError("unexpected lookup $it") },
            persistAdded = { added += it },
            persistUpdated = {}
        )

        val occupied = mapOf(oldPath.absolutePath to "old-hash")
        val target = RescanTargetFile.resolve(filesDir, "book.epub", "new-hash", occupied)
        val imported = book("new", filePath = target.absolutePath, fileHash = "new-hash")

        val counts = engine.reconcile(listOf(ScannedFile.Imported(imported)))

        assertEquals(RescanCounts(added = 1), counts)
        val persisted = added.single()
        assertEquals("new-hash", persisted.fileHash)
        assertNotEquals("old record path must not be reused after content changed", oldPath.absolutePath, persisted.filePath)
        assertEquals("legacy", existing.stableId)
        assertEquals("old-hash", existing.fileHash)
    }

    @Test
    fun `name collision does not affect classification`() = runBlocking {
        val added = mutableListOf<LibraryBook>()
        val engine = engine(
            loadExisting = { null },
            persistAdded = { added += it }
        )

        val counts = engine.reconcile(
            listOf(
                ScannedFile.Imported(book("a", fileHash = "h1")),
                ScannedFile.Imported(book("a", fileHash = "h2"))
            )
        )

        assertEquals(RescanCounts(added = 2), counts)
        assertEquals(2, added.distinctBy { it.fileHash }.size)
    }

    @Test
    fun `changed content with a known stableId updates in place, preserves reading state, and adds no duplicate`() = runBlocking {
        val updated = mutableListOf<LibraryBook>()
        val added = mutableListOf<LibraryBook>()
        val prior = book(
            stableId = "stable-id",
            filePath = "/files/book.epub",
            fileHash = "old-hash",
            lastLocatorJson = "{locator}",
            readingStatus = ReadingStatus.READING
        )
        val engine = engine(
            loadExisting = { null },
            persistAdded = { added += it },
            persistUpdated = { updated += it },
            lookupByStableId = { if (it == "stable-id") prior else null }
        )

        // Content changed: new hash, but the same stable identity already exists.
        val imported = book(
            stableId = "stable-id",
            filePath = "/files/book-2.epub",
            fileHash = "new-hash"
        )
        val counts = engine.reconcile(listOf(ScannedFile.Imported(imported)))

        assertEquals(RescanCounts(updated = 1), counts)
        assertEquals(emptyList<LibraryBook>(), added)
        val persisted = updated.single()
        assertEquals("stable-id", persisted.stableId)
        assertEquals("/files/book-2.epub", persisted.filePath)
        assertEquals("new-hash", persisted.fileHash)
        // Reading state survives the content change.
        assertEquals("{locator}", persisted.lastLocatorJson)
        assertEquals(ReadingStatus.READING, persisted.readingStatus)
    }

    @Test
    fun `same content in two scanned occurrences persists as one existing record`() = runBlocking {
        val updated = mutableListOf<LibraryBook>()
        val added = mutableListOf<LibraryBook>()
        val existing = book("b1", filePath = "/files/book.epub", fileHash = "X")
        // Second occurrence resolves to the same path because the shared
        // occupied map pins identical content to the same target.
        val engine = engine(
            loadExisting = { if (it == "X") existing else null },
            persistAdded = { added += it },
            persistUpdated = { updated += it }
        )

        val counts = engine.reconcile(
            listOf(
                ScannedFile.Imported(book("b1", filePath = "/files/book.epub", fileHash = "X")),
                ScannedFile.Imported(book("b1", filePath = "/files/book.epub", fileHash = "X"))
            )
        )

        assertEquals(RescanCounts(skipped = 2), counts)
        assertEquals(emptyList<LibraryBook>(), added)
        assertEquals(emptyList<LibraryBook>(), updated)
    }

    @Test
    fun `a second file of the same publication updates one record instead of adding a row`() =
        runBlocking {
            val added = mutableListOf<LibraryBook>()
            val updated = mutableListOf<LibraryBook>()
            val existing = book(
                stableId = "identifier:urn:isbn:84:hash:first-hash",
                filePath = "/old/84.epub",
                fileHash = "first-hash",
                lastLocatorJson = "{saved-locator}",
                readingStatus = ReadingStatus.READING
            )
            val engine = engine(
                loadExisting = { null },
                persistAdded = { added += it },
                persistUpdated = { updated += it },
                lookupByStableId = { null },
                lookupByPublication = { pub ->
                    existing.takeIf { pub == "urn:isbn:84" }
                }
            )

            val counts = engine.reconcile(
                listOf(
                    ScannedFile.Imported(
                        book(
                            stableId = "identifier:urn:isbn:84:hash:second-hash",
                            filePath = "/calibre/84-copy.epub",
                            fileHash = "second-hash"
                        )
                    )
                )
            )

            assertEquals(RescanCounts(updated = 1), counts)
            assertEquals(0, added.size)
            val kept = updated.single()
            assertEquals(existing.stableId, kept.stableId)
            assertEquals("/calibre/84-copy.epub", kept.filePath)
            assertEquals("second-hash", kept.fileHash)
            assertEquals("{saved-locator}", kept.lastLocatorJson)
            assertEquals(ReadingStatus.READING, kept.readingStatus)
        }

    @Test
    fun `a different publication is still added`() = runBlocking {
        val added = mutableListOf<LibraryBook>()
        val engine = engine(
            loadExisting = { null },
            persistAdded = { added += it },
            lookupByStableId = { null },
            lookupByPublication = { null }
        )

        val counts = engine.reconcile(
            listOf(
                ScannedFile.Imported(
                    book(stableId = "identifier:urn:isbn:99:hash:new-hash", fileHash = "new-hash")
                )
            )
        )

        assertEquals(RescanCounts(added = 1), counts)
        assertEquals(1, added.size)
    }

    private fun engine(
        loadExisting: suspend (String) -> LibraryBook?,
        persistAdded: suspend (LibraryBook) -> Unit,
        persistUpdated: suspend (LibraryBook) -> Unit = {},
        lookupByStableId: (suspend (String) -> LibraryBook?)? = null,
        lookupByPublication: (suspend (String) -> LibraryBook?)? = null
    ) = RescanEngine(
        loadExisting = loadExisting,
        persistAdded = persistAdded,
        persistUpdated = persistUpdated,
        lookupByStableId = lookupByStableId,
        lookupByPublication = lookupByPublication
    )

    private fun book(
        stableId: String,
        filePath: String = "/$stableId.epub",
        fileHash: String = "hash-$stableId",
        lastLocatorJson: String? = null,
        readingStatus: ReadingStatus = ReadingStatus.UNREAD
    ) = LibraryBook(
        stableId = stableId,
        title = stableId,
        authors = listOf("Author"),
        language = "en",
        description = null,
        publisher = null,
        publishedAtEpochMillis = null,
        filePath = filePath,
        fileHash = fileHash,
        addedAtEpochMillis = 1L,
        pageCount = null,
        coverPath = null,
        koreaderHash = null,
        lastReadAtEpochMillis = null,
        lastLocatorJson = lastLocatorJson,
        readingStatus = readingStatus
    )
}
