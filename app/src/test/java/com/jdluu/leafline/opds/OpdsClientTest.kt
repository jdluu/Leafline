package com.jdluu.leafline.opds

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class OpdsClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OpdsClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OpdsClient()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun fetchFeed_aPageLargerThanAnyFeedFailsWithAPlainMessage() = runBlocking {
        val oversized = okio.Buffer().write(ByteArray((MAX_FEED_BYTES + 1).toInt()))
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/atom+xml")
                .setChunkedBody(oversized, 256 * 1024)
        )

        val result = client.fetchFeed(server.url("/huge").toString())

        assertTrue(result.isFailure)
        assertEquals("This catalog page is too large to open.", result.exceptionOrNull()?.message)
    }

    @Test
    fun fetchFeed_aRejectedSignInIsToldApartFromAMissingOne() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(401))
        val feedUrl = server.url("/opds").toString()

        val anonymous = client.fetchFeed(feedUrl).exceptionOrNull()?.let(::opdsFailureMessage)
        val signedIn = client.fetchFeed(feedUrl, authHeader = "Basic dXNlcjpwYXNz")
            .exceptionOrNull()?.let(::opdsFailureMessage)

        assertEquals(
            "This catalog needs a sign-in. Edit the catalog to add your username and password. (HTTP 401)",
            anonymous
        )
        assertEquals("The catalog didn't accept your sign-in. Edit the catalog to check it. (HTTP 401)", signedIn)
    }

    @Test
    fun fetchFeed_aWebPageFailsWithAPlainMessage() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody("<!doctype html><html><body><p>Welcome</p></body></html>")
        )

        val result = client.fetchFeed(server.url("/").toString())

        assertEquals(
            "This address doesn't lead to a catalog. Check the catalog's OPDS address, which often ends in /opds.",
            result.exceptionOrNull()?.let(::opdsFailureMessage)
        )
    }

    @Test
    fun readAtMost_returnsEverythingWithinTheLimitAndNothingPastIt() {
        assertEquals(10, readAtMost(java.io.ByteArrayInputStream(ByteArray(10)), maxBytes = 10)?.size)
        assertEquals(null, readAtMost(java.io.ByteArrayInputStream(ByteArray(11)), maxBytes = 10))
    }

    @Test
    fun fetchFeed_transmitsAuthorizationHeaderWhenProvided() = runBlocking {
        val sampleFeedXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <id>urn:catalog</id>
              <title>Authenticated Feed</title>
              <updated>2026-11-15T12:00:00Z</updated>
            </feed>
        """.trimIndent()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/atom+xml")
                .setBody(sampleFeedXml)
        )

        val feedUrl = server.url("/opds").toString()
        val result = client.fetchFeed(feedUrl, authHeader = "Basic dXNlcjpwYXNz")

        assertTrue(result.isSuccess)
        val recordedRequest = server.takeRequest()
        assertEquals("Basic dXNlcjpwYXNz", recordedRequest.getHeader("Authorization"))
    }

    @Test
    fun searchFeed_substitutesQueryAndAttachesAuth() = runBlocking {
        val sampleSearchXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <id>urn:search</id>
              <title>Search Results</title>
              <updated>2026-11-15T12:00:00Z</updated>
            </feed>
        """.trimIndent()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/atom+xml")
                .setBody(sampleSearchXml)
        )

        val searchTemplate = "${server.url("/search")}?q={searchTerms}"
        val result = client.searchFeed(searchTemplate, "Frankenstein Mary", authHeader = "Bearer secret-token")

        assertTrue(result.isSuccess)
        val recordedRequest = server.takeRequest()
        assertEquals("/search?q=Frankenstein%20Mary", recordedRequest.path)
        assertEquals("Bearer secret-token", recordedRequest.getHeader("Authorization"))
    }

    @Test
    fun searchFeed_keepsCredentialsFromAnotherServerNamedBySearchDescription() = runBlocking {
        val other = MockWebServer()
        other.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """<OpenSearchDescription><Url template="${other.url("/find")}?q={searchTerms}"/></OpenSearchDescription>"""
                )
            )
            other.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "application/atom+xml")
                    .setBody("""<feed xmlns="http://www.w3.org/2005/Atom"><id>r</id><title>Results</title></feed>""")
            )

            client.searchFeed(server.url("/opensearch.xml").toString(), "Dracula", authHeader = "Basic dXNlcjpwYXNz")

            assertEquals("Basic dXNlcjpwYXNz", server.takeRequest().getHeader("Authorization"))
            val search = other.takeRequest()
            assertEquals("/find?q=Dracula", search.path)
            assertEquals(null, search.getHeader("Authorization"))
        } finally {
            other.shutdown()
        }
    }

    /** The shape of Calibre-Web's /opds/osd: no telling name, a web page first, relative addresses. */
    @Test
    fun searchFeed_readsTheCalibreWebSearchDescription() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """
                <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
                  <Url type="text/html" template="/opds/search/{searchTerms}"/>
                  <Url type="application/atom+xml" template="/opds/search?query={searchTerms}"/>
                </OpenSearchDescription>
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/atom+xml")
                .setBody("""<feed xmlns="http://www.w3.org/2005/Atom"><id>r</id><title>Results</title></feed>""")
        )

        client.searchFeed(server.url("/opds/osd").toString(), "Jane Eyre")

        assertEquals("/opds/osd", server.takeRequest().path)
        assertEquals("/opds/search?query=Jane%20Eyre", server.takeRequest().path)
    }

    @Test
    fun searchFeed_resolvesOpenSearchDescriptionXml() = runBlocking {
        val openSearchXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
              <ShortName>Catalog Search</ShortName>
              <Url type="application/atom+xml" template="${server.url("/opds/find")}?query={searchTerms}"/>
            </OpenSearchDescription>
        """.trimIndent()

        val searchResultXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <id>urn:results</id>
              <title>Query Results</title>
              <updated>2026-11-15T12:00:00Z</updated>
            </feed>
        """.trimIndent()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/opensearchdescription+xml")
                .setBody(openSearchXml)
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/atom+xml")
                .setBody(searchResultXml)
        )

        val openSearchUrl = server.url("/opensearch.xml").toString()
        val result = client.searchFeed(openSearchUrl, "Dracula", authHeader = "Basic dXNlcjpwYXNz")

        assertTrue(result.isSuccess)

        val firstReq = server.takeRequest()
        assertEquals("/opensearch.xml", firstReq.path)
        assertEquals("Basic dXNlcjpwYXNz", firstReq.getHeader("Authorization"))

        val secondReq = server.takeRequest()
        assertEquals("/opds/find?query=Dracula", secondReq.path)
        assertEquals("Basic dXNlcjpwYXNz", secondReq.getHeader("Authorization"))
    }

    @Test
    fun downloadEpubFile_attachesAuthAndSavesFile() = runBlocking {
        val fakeEpubData = "PK\u0003\u0004fake-epub-binary-data"
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/epub+zip")
                .setBody(fakeEpubData)
        )

        val tempDir = File.createTempFile("test_dest", "").also { it.delete(); it.mkdirs() }
        val targetFile = File(tempDir, "downloaded.epub")

        try {
            val downloadUrl = server.url("/books/book.epub").toString()
            val result = client.downloadEpubFile(downloadUrl, targetFile, authHeader = "Basic dXNlcjpwYXNz")

            assertTrue(result.isSuccess)
            val recordedReq = server.takeRequest()
            assertEquals("Basic dXNlcjpwYXNz", recordedReq.getHeader("Authorization"))
            assertTrue(targetFile.exists())
            assertEquals(fakeEpubData, targetFile.readText())
        } finally {
            targetFile.delete()
            tempDir.delete()
        }
    }

    @Test
    fun downloadEpubFile_aFileLargerThanTheCapLeavesNothingBehind() = runBlocking {
        val body = "PK\u0003\u0004" + "x".repeat(4_000)
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))
        server.enqueue(MockResponse().setResponseCode(200).setChunkedBody(body, 512))
        val tempDir = File.createTempFile("test_dest", "").also { it.delete(); it.mkdirs() }

        try {
            for (name in listOf("declared.epub", "streamed.epub")) {
                val targetFile = File(tempDir, name)
                val result = client.downloadEpubFile(server.url("/books/$name").toString(), targetFile, maxBytes = 1_000)

                assertEquals(
                    "This file is too large to download as a book.",
                    result.exceptionOrNull()?.let(::opdsFailureMessage)
                )
                assertEquals(emptyList<String>(), tempDir.list()!!.toList())
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun downloadEpubFile_reportsProgressOncePerPercent() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("PK\u0003\u0004" + "x".repeat(2_000_000)))
        val tempDir = File.createTempFile("test_dest", "").also { it.delete(); it.mkdirs() }
        val reports = mutableListOf<Float>()

        try {
            val result = client.downloadEpubFile(server.url("/books/b.epub").toString(), File(tempDir, "b.epub")) {
                reports += it
            }

            assertTrue(result.isSuccess)
            assertTrue("${reports.size} reports", reports.size <= 102)
            assertEquals(1f, reports.last())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun downloadEpubFile_aMissingFileBlamesTheFileNotTheCatalog() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        val tempDir = File.createTempFile("test_dest", "").also { it.delete(); it.mkdirs() }
        val targetFile = File(tempDir, "missing.epub")

        try {
            val result = client.downloadEpubFile(server.url("/books/gone.epub").toString(), targetFile)

            assertEquals(
                "The catalog doesn't have this book's file anymore. Refresh the catalog and try again. (HTTP 404)",
                result.exceptionOrNull()?.let(::opdsFailureMessage)
            )
            assertTrue(!targetFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun fetchFeed_coroutineCancellationCancelsInFlightRequestImmediately() = runBlocking {
        val releaseServer = java.util.concurrent.CountDownLatch(1)
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                releaseServer.await(10, java.util.concurrent.TimeUnit.SECONDS)
                return MockResponse().setResponseCode(200).setBody("<feed/>")
            }
        }

        try {
            var failureCaught: Throwable? = null
            val elapsedMs = kotlin.system.measureTimeMillis {
                val job = launch(Dispatchers.Default) {
                    try {
                        client.fetchFeed(server.url("/slow").toString())
                    } catch (e: Throwable) {
                        failureCaught = e
                        throw e
                    }
                }
                delay(50L)
                job.cancel()
                job.join()
            }

            assertTrue(
                "Expected cancellation to abort quickly without waiting 10s, took ${elapsedMs}ms",
                elapsedMs < 3000L
            )
            assertTrue(failureCaught is CancellationException)
        } finally {
            releaseServer.countDown()
        }
    }

    @Test
    fun downloadEpubFile_coroutineCancellationCleansUpTempFile() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/epub+zip")
                .setBody("PK\u0003\u0004" + "A".repeat(1024))
                .throttleBody(64, 500, java.util.concurrent.TimeUnit.MILLISECONDS)
        )

        val tempDir = File.createTempFile("test_cancel_dl", "").also { it.delete(); it.mkdirs() }
        val targetFile = File(tempDir, "cancelled.epub")
        val tempFile = File(tempDir, "cancelled.epub.downloading")

        try {
            var caught: Throwable? = null
            val job = launch(Dispatchers.Default) {
                try {
                    client.downloadEpubFile(server.url("/slow.epub").toString(), targetFile)
                } catch (e: Throwable) {
                    caught = e
                    throw e
                }
            }
            delay(100L)
            job.cancel()
            job.join()

            assertTrue(caught is CancellationException)
            assertTrue(!targetFile.exists())
            assertTrue(!tempFile.exists())
        } finally {
            targetFile.delete()
            tempFile.delete()
            tempDir.delete()
        }
    }
}
