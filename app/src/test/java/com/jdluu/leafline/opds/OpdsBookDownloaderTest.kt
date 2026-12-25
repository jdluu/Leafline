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

@RunWith(RobolectricTestRunner::class)
class OpdsBookDownloaderTest {

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val repository = LibraryRepositoryImpl(InMemoryBookDataSource())
    private var clock = 1L
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        (downloadedFiles() + partialFiles()).forEach { it.delete() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `a download lands in the library with its file`() = runBlocking {
        server.enqueue(MockResponse().setBody("epub bytes"))

        val outcome = download(downloader())

        assertTrue("Expected success, was $outcome", outcome is DownloadOutcome.Added)
        val book = repository.getAllBooks().first().single()
        assertArrayEquals("epub bytes".toByteArray(), File(book.filePath).readBytes())
        assertEquals(listOf(File(book.filePath).name), downloadedFiles().map { it.name })
    }

    @Test
    fun `downloading the same book again keeps the reading place and one file`() = runBlocking {
        server.enqueue(MockResponse().setBody("epub bytes"))
        server.enqueue(MockResponse().setBody("epub bytes"))
        val downloader = downloader()
        download(downloader)
        val first = repository.getAllBooks().first().single()
        repository.updateBook(first.copy(lastLocatorJson = "{\"href\":\"ch3\"}", lastReadAtEpochMillis = 42L))

        download(downloader)

        val stored = repository.getAllBooks().first().single()
        assertEquals("{\"href\":\"ch3\"}", stored.lastLocatorJson)
        assertTrue("The stored file must exist", File(stored.filePath).isFile)
        assertEquals(1, downloadedFiles().size)
    }

    @Test
    fun `a file that is not a readable EPUB is reported and removed`() = runBlocking {
        server.enqueue(MockResponse().setBody("<html>Please sign in</html>"))

        val outcome = download(downloader(importer = { _, _ -> null }))

        assertTrue("Expected an error, was $outcome", outcome is DownloadOutcome.Failed)
        assertTrue(repository.getAllBooks().first().isEmpty())
        assertTrue(downloadedFiles().isEmpty())
    }

    @Test
    fun `a DRM-protected download is reported as protected and removed`() = runBlocking {
        server.enqueue(MockResponse().setBody("locked epub bytes"))

        val outcome = download(downloader(importer = { _, _ -> throw DrmProtectedEpubException() }))

        assertEquals(DownloadOutcome.Failed(DownloadFailure.DRM_PROTECTED), outcome)
        assertTrue(repository.getAllBooks().first().isEmpty())
        assertTrue(downloadedFiles().isEmpty())
    }

    @Test
    fun `a connection lost halfway is worth retrying and leaves no book`() = runBlocking {
        server.enqueue(
            MockResponse().setBody("x".repeat(100_000))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )

        val outcome = download(downloader())

        assertTrue("Expected an interruption, was $outcome", outcome is DownloadOutcome.Interrupted)
        assertTrue(repository.getAllBooks().first().isEmpty())
        assertTrue(downloadedFiles().isEmpty())
        assertTrue(partialFiles().isEmpty())
    }

    @Test
    fun `a download cut off halfway continues where it stopped`() = runBlocking {
        val body = "0123456789".repeat(20_000)
        server.enqueue(
            MockResponse().setBody(body).setHeader("ETag", "\"v1\"")
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )
        val downloader = downloader()
        assertTrue(download(downloader) is DownloadOutcome.Interrupted)
        val have = partialFiles().single { it.name.endsWith(".part") }.length().toInt()
        assertTrue("Some of the book must have arrived", have > 0)
        server.enqueue(
            MockResponse().setResponseCode(206).setBody(body.drop(have))
                .setHeader("Content-Range", "bytes $have-${body.length - 1}/${body.length}")
        )

        val outcome = download(downloader)

        assertTrue("Expected success, was $outcome", outcome is DownloadOutcome.Added)
        assertEquals(body, File(repository.getAllBooks().first().single().filePath).readText())
        server.takeRequest()
        val second = server.takeRequest()
        assertEquals("bytes=$have-", second.getHeader("Range"))
        assertEquals("\"v1\"", second.getHeader("If-Range"))
        assertTrue(partialFiles().isEmpty())
    }

    @Test
    fun `a book that changed on the server is downloaded from the start`() = runBlocking {
        server.enqueue(
            MockResponse().setBody("old".repeat(50_000)).setHeader("ETag", "\"v1\"")
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )
        val downloader = downloader()
        download(downloader)
        server.enqueue(MockResponse().setBody("the new edition").setHeader("ETag", "\"v2\""))

        download(downloader)

        assertEquals("the new edition", File(repository.getAllBooks().first().single().filePath).readText())
    }

    @Test
    fun `a range the server refuses starts over next time`() = runBlocking {
        server.enqueue(
            MockResponse().setBody("x".repeat(100_000)).setHeader("ETag", "\"v1\"")
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )
        server.enqueue(MockResponse().setResponseCode(416))
        server.enqueue(MockResponse().setBody("whole book"))
        val downloader = downloader()
        download(downloader)

        assertTrue(download(downloader) is DownloadOutcome.Interrupted)
        assertTrue(download(downloader) is DownloadOutcome.Added)

        repeat(2) { server.takeRequest() }
        assertEquals(null, server.takeRequest().getHeader("Range"))
    }

    @Test
    fun `a busy server is worth retrying and a missing file is not`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(429))
        server.enqueue(MockResponse().setResponseCode(404))

        assertTrue(download(downloader()) is DownloadOutcome.Interrupted)
        assertTrue(download(downloader()) is DownloadOutcome.Interrupted)
        assertTrue(download(downloader()) is DownloadOutcome.Failed)
    }

    @Test
    fun `a full phone fails before asking the server`() = runBlocking {
        val outcome = download(downloader(freeBytes = { 1_000L }))

        assertEquals(
            "Your phone is out of storage. Free up some space and try again.",
            (outcome as DownloadOutcome.Failed).message
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `a refused download leaves no book and no file`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))

        val outcome = download(downloader())

        assertTrue("Expected an error, was $outcome", outcome is DownloadOutcome.Failed)
        assertTrue(repository.getAllBooks().first().isEmpty())
        assertTrue(downloadedFiles().isEmpty())
    }

    @Test
    fun `a download whose file has no title takes the catalog's title`() = runBlocking {
        server.enqueue(MockResponse().setBody("epub bytes"))

        download(downloader(importer = { file, hash ->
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

    private fun downloader(
        importer: Importer = Importer { file, hash ->
            LibraryBook(
                stableId = BookIdentity.from("urn:persuasion", hash),
                title = "Persuasion",
                filePath = file.absolutePath,
                fileHash = hash
            )
        },
        catalogCover: suspend (String, String?) -> android.graphics.Bitmap? = { _, _ -> null },
        freeBytes: () -> Long = { Long.MAX_VALUE }
    ) = OpdsBookDownloader(
        context = context,
        opdsClient = OpdsClient(),
        importer = object : EpubImporter {
            override suspend fun importEpub(file: File, fileHash: String) = importer.import(file, fileHash)
        },
        importReconciler = LibraryImportReconciler(repository) { File(it).delete() },
        catalogCover = catalogCover,
        coverCache = lazy { com.jdluu.leafline.library.cover.CoverCache(coversDir) },
        freeBytes = freeBytes
    )

    private val coversDir by lazy { File(context.cacheDir, "test-covers").apply { deleteRecursively(); mkdirs() } }

    private suspend fun download(
        downloader: OpdsBookDownloader,
        coverUrl: String? = null,
        coverAuthHeader: String? = null
    ): DownloadOutcome = downloader.download(
        BookDownload(
            url = server.url("/persuasion.epub").toString(),
            title = "Persuasion",
            coverUrl = coverUrl,
            queuedAt = clock++
        ),
        coverAuthHeader = coverAuthHeader
    )

    @Test
    fun `a book whose file has no cover takes the catalog's`() = runBlocking {
        server.enqueue(MockResponse().setBody("epub bytes"))
        val asked = mutableListOf<Pair<String, String?>>()
        val downloader = downloader(catalogCover = { url, auth ->
            asked += url to auth
            android.graphics.Bitmap.createBitmap(40, 60, android.graphics.Bitmap.Config.ARGB_8888)
        })

        download(downloader, coverUrl = "https://books.example/cover?2026-12-13T04:50:12Z", coverAuthHeader = "Basic abc")

        val book = repository.getAllBooks().first().single()
        assertEquals(listOf("https://books.example/cover?2026-12-13T04:50:12Z" to "Basic abc"), asked)
        assertTrue("The cover must be stored", File(checkNotNull(book.coverPath)).length() > 0)
    }

    @Test
    fun `a file's own cover wins over the catalog's`() = runBlocking {
        server.enqueue(MockResponse().setBody("epub bytes"))
        var asked = false
        val downloader = downloader(
            importer = Importer { file, hash ->
                LibraryBook(
                    stableId = BookIdentity.from("urn:persuasion", hash),
                    title = "Persuasion",
                    filePath = file.absolutePath,
                    fileHash = hash,
                    coverPath = "/covers/own.cover"
                )
            },
            catalogCover = { _, _ -> asked = true; null }
        )

        download(downloader, coverUrl = "https://books.example/cover.jpg")

        assertEquals("/covers/own.cover", repository.getAllBooks().first().single().coverPath)
        assertEquals(false, asked)
    }

    @Test
    fun `a catalog cover that fails to load leaves the book without one`() = runBlocking {
        server.enqueue(MockResponse().setBody("epub bytes"))
        val downloader = downloader(catalogCover = { _, _ -> throw java.io.IOException("offline") })

        val outcome = download(downloader, coverUrl = "https://books.example/cover.jpg")

        assertTrue("Expected success, was $outcome", outcome is DownloadOutcome.Added)
        assertEquals(null, repository.getAllBooks().first().single().coverPath)
    }

    private fun downloadedFiles(): List<File> =
        context.filesDir.listFiles().orEmpty().filter { it.isFile && it.name.startsWith("Persuasion_") }

    private fun partialFiles(): List<File> =
        File(context.filesDir, OpdsBookDownloader.PARTIALS_DIRECTORY).listFiles().orEmpty().toList()
}
