package com.jdluu.leafline.opds

import androidx.test.core.app.ApplicationProvider
import com.jdluu.leafline.DrmProtectedEpubException
import com.jdluu.leafline.EpubImporter
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.BookMetadataMapper
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.LibraryImportReconciler
import com.jdluu.leafline.library.data.InMemoryBookDataSource
import com.jdluu.leafline.library.data.LibraryRepositoryImpl
import com.jdluu.leafline.opds.model.DownloadFailure
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** A catalog download from the HTTP response to the library record and the file on disk. */
@RunWith(RobolectricTestRunner::class)
class OpdsDownloadManagerTest {

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val repository = LibraryRepositoryImpl(InMemoryBookDataSource())
    private val job = Job()
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        downloadedFiles().forEach { it.delete() }
    }

    @After
    fun tearDown() {
        job.cancel()
        server.shutdown()
    }

    @Test
    fun `a download lands in the library with its file`() = runBlocking {
        server.enqueue(MockResponse().setBody("epub bytes"))

        val status = download(manager())

        assertTrue("Expected success, was $status", status is DownloadStatus.Success)
        val book = repository.getAllBooks().first().single()
        assertArrayEquals("epub bytes".toByteArray(), File(book.filePath).readBytes())
        assertEquals(listOf(File(book.filePath).name), downloadedFiles().map { it.name })
    }

    @Test
    fun `downloading the same book again keeps the reading place and one file`() = runBlocking {
        server.enqueue(MockResponse().setBody("epub bytes"))
        server.enqueue(MockResponse().setBody("epub bytes"))
        val manager = manager()
        download(manager)
        val first = repository.getAllBooks().first().single()
        repository.updateBook(first.copy(lastLocatorJson = "{\"href\":\"ch3\"}", lastReadAtEpochMillis = 42L))

        download(manager)

        val stored = repository.getAllBooks().first().single()
        assertEquals("{\"href\":\"ch3\"}", stored.lastLocatorJson)
        assertTrue("The stored file must exist", File(stored.filePath).isFile)
        assertEquals(1, downloadedFiles().size)
    }

    @Test
    fun `a file that is not a readable EPUB is reported and removed`() = runBlocking {
        server.enqueue(MockResponse().setBody("<html>Please sign in</html>"))

        val status = download(manager(importer = { _, _ -> null }))

        assertTrue("Expected an error, was $status", status is DownloadStatus.Error)
        assertTrue(repository.getAllBooks().first().isEmpty())
        assertTrue(downloadedFiles().isEmpty())
    }

    @Test
    fun `a DRM-protected download is reported as protected and removed`() = runBlocking {
        server.enqueue(MockResponse().setBody("locked epub bytes"))

        val status = download(manager(importer = { _, _ -> throw DrmProtectedEpubException() }))

        assertEquals(DownloadStatus.Error(DownloadFailure.DRM_PROTECTED), status)
        assertTrue(repository.getAllBooks().first().isEmpty())
        assertTrue(downloadedFiles().isEmpty())
    }

    @Test
    fun `a connection lost halfway leaves no book and no partial file`() = runBlocking {
        server.enqueue(
            MockResponse().setBody("x".repeat(100_000))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )

        val status = download(manager())

        assertTrue("Expected an error, was $status", status is DownloadStatus.Error)
        assertTrue(repository.getAllBooks().first().isEmpty())
        assertTrue(downloadedFiles().isEmpty())
    }

    @Test
    fun `a refused download leaves no book and no file`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))

        val status = download(manager())

        assertTrue("Expected an error, was $status", status is DownloadStatus.Error)
        assertTrue(repository.getAllBooks().first().isEmpty())
        assertTrue(downloadedFiles().isEmpty())
    }

    @Test
    fun `a download whose file has no title takes the catalog's title`() = runBlocking {
        server.enqueue(MockResponse().setBody("epub bytes"))

        download(manager(importer = { file, hash ->
            LibraryBook(
                stableId = BookIdentity.from(null, hash),
                title = BookMetadataMapper.UNTITLED,
                filePath = file.absolutePath,
                fileHash = hash
            )
        }))

        assertEquals("Persuasion", repository.getAllBooks().first().single().title)
    }

    private fun interface Importer {
        fun import(file: File, hash: String): LibraryBook?
    }

    private fun manager(
        importer: Importer = Importer { file, hash ->
            LibraryBook(
                stableId = BookIdentity.from("urn:persuasion", hash),
                title = "Persuasion",
                filePath = file.absolutePath,
                fileHash = hash
            )
        }
    ) = OpdsDownloadManager(
        context = context,
        opdsClient = OpdsClient(),
        importer = object : EpubImporter {
            override suspend fun importEpub(file: File, fileHash: String) = importer.import(file, fileHash)
        },
        importReconciler = LibraryImportReconciler(repository) { File(it).delete() },
        scope = CoroutineScope(job + Dispatchers.IO)
    )

    private suspend fun download(manager: OpdsDownloadManager): DownloadStatus? {
        val book = OpdsBook(
            id = "persuasion",
            title = "Persuasion",
            downloadUrl = server.url("/persuasion.epub").toString()
        )
        manager.downloadAndImport(book)
        job.children.forEach { it.join() }
        return manager.downloadStatuses.value[book.id]
    }

    private fun downloadedFiles(): List<File> =
        context.filesDir.listFiles().orEmpty().filter { it.isFile && it.name.startsWith("Persuasion_") }
}
