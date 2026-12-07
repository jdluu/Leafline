package com.jdluu.leafline.opds

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpdsCoverSizeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val server = MockWebServer()

    @Before
    fun setUp() {
        server.start()
        OpdsCoverLoader.configureHttpClient(OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `a copy within the limit is complete`() {
        val out = ByteArrayOutputStream()
        assertTrue(OpdsCoverLoader.copyAtMost(ByteArrayInputStream(ByteArray(100)), out, maxBytes = 100))
        assertEquals(100, out.size())
    }

    @Test
    fun `a copy past the limit stops`() {
        val out = ByteArrayOutputStream()
        assertFalse(OpdsCoverLoader.copyAtMost(ByteArrayInputStream(ByteArray(101)), out, maxBytes = 100))
    }

    @Test
    fun `a cover larger than the limit is skipped and leaves nothing in the cache`() = runBlocking {
        val oversized = Buffer().write(ByteArray((OpdsCoverLoader.MAX_COVER_BYTES + 1).toInt()))
        // Chunked, so no Content-Length warns the loader in advance.
        server.enqueue(MockResponse().setChunkedBody(oversized, 64 * 1024))

        val bitmap = OpdsCoverLoader.loadCover(server.url("/huge.jpg").toString(), tempFolder.root)

        assertNull(bitmap)
        assertEquals(emptyList<String>(), tempFolder.root.list()!!.toList())
    }

    @Test
    fun `a cover whose declared size is over the limit is not downloaded`() = runBlocking {
        server.enqueue(
            MockResponse()
                .setBody(Buffer().write(ByteArray(16)))
                // After setBody, which writes its own Content-Length.
                .setHeader("Content-Length", OpdsCoverLoader.MAX_COVER_BYTES + 1)
        )

        assertNull(OpdsCoverLoader.loadCover(server.url("/declared.jpg").toString(), tempFolder.root))
        assertEquals(emptyList<String>(), tempFolder.root.list()!!.toList())
    }
}
