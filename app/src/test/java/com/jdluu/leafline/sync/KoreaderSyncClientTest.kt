package com.jdluu.leafline.sync

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KoreaderSyncClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: KoreaderSyncClient

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        client = KoreaderSyncClient()
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    private fun baseUrl(): String {
        return server.url("/api/koreader").toString().trimEnd('/')
    }

    private fun recordedPath(): String {
        return server.takeRequest().path.orEmpty()
    }

    @Test
    fun `auth returns true on 200`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200))

        val result = client.auth(baseUrl(), "user", "pass")

        assertTrue(result)
        val request = server.takeRequest()
        assertEquals("/api/koreader/users/auth", request.path)
        // KOReader sync protocol: X-Auth-User + X-Auth-Key (md5 of the key phrase)
        val expectedMd5 = java.security.MessageDigest.getInstance("MD5")
            .digest("pass".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals("user", request.getHeader("X-Auth-User"))
        assertEquals(expectedMd5, request.getHeader("X-Auth-Key"))
    }

    @Test
    fun `auth returns false on 401`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))

        val result = client.auth(baseUrl(), "user", "wrong")

        assertFalse(result)
    }

    @Test
    fun `auth throws on unexpected status`() {
        server.enqueue(MockResponse().setResponseCode(500))

        var thrown: KoreaderSyncException? = null
        try {
            runBlocking { client.auth(baseUrl(), "user", "pass") }
        } catch (e: KoreaderSyncException) {
            thrown = e
        }

        assertEquals(500, thrown?.statusCode)
    }

    @Test
    fun `getProgress parses response fields`() = runBlocking {
        val body = """
            {"document": "abc123", "percentage": 0.425, "progress": "/body/DocFragment[3]/body/p[2]/text().0",
             "device": "Pixel 7", "device_id": "uuid-1", "timestamp": 1724390400000}
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))

        val progress = client.getProgress(baseUrl(), "user", "pass", "abc123")

        assertEquals("abc123", progress?.document)
        assertEquals(42.5, progress?.percentage!!, 0.0001)
        assertEquals("/body/DocFragment[3]/body/p[2]/text().0", progress?.progress)
        assertEquals("Pixel 7", progress?.device)
        assertEquals("uuid-1", progress?.deviceId)
        assertEquals(1724390400000L, progress?.timestamp)
        assertEquals("/api/koreader/syncs/progress/abc123", recordedPath())
    }

    @Test
    fun `getProgress returns null on 404`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))

        val progress = client.getProgress(baseUrl(), "user", "pass", "missing")

        assertNull(progress)
    }

    @Test
    fun `putProgress sends json body with expected fields`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200))
        val push = KoreaderPushProgress(
            document = "hash-1",
            percentage = 33.256789,
            progress = "/body/DocFragment[2].0",
            device = "Leafline",
            deviceId = "device-uuid",
            timestamp = 1724390400123L
        )

        client.putProgress(baseUrl(), "user", "pass", push)

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/koreader/syncs/progress", request.path)
        assertEquals("application/json; charset=utf-8", request.getHeader("Content-Type"))
        val sentBody = request.body.readUtf8()
        val parsed = com.google.gson.JsonParser.parseString(sentBody).asJsonObject
        assertEquals(1724390400L, parsed.get("timestamp").asLong)
        assertEquals("hash-1", parsed.get("document").asString)
        assertEquals("0.3326", parsed.get("percentage").asString)
        assertEquals("/body/DocFragment[2].0", parsed.get("progress").asString)
        assertEquals("application/vnd.koreader.v1+json", request.getHeader("Accept"))
        assertEquals("Leafline", parsed.get("device").asString)
        assertEquals("device-uuid", parsed.get("device_id").asString)
    }

    @Test
    fun `putProgress throws on error status`() {
        server.enqueue(MockResponse().setResponseCode(403))

        var thrown: KoreaderSyncException? = null
        try {
            runBlocking {
                client.putProgress(
                    baseUrl(),
                    "user",
                    "pass",
                    KoreaderPushProgress(
                        document = "hash-1",
                        percentage = 10.0,
                        progress = "p1",
                        device = "Leafline",
                        deviceId = "uuid",
                        timestamp = 1L
                    )
                )
            }
        } catch (e: KoreaderSyncException) {
            thrown = e
        }

        assertEquals(403, thrown?.statusCode)
    }

    @Test
    fun `putProgress for a book the server does not hold says so`() {
        // Grimmory's answer for a file that matches none in its library.
        server.enqueue(
            MockResponse().setResponseCode(404)
                .setBody("""{"message":"Book not found for hash hash-1","status":404}""")
        )

        val thrown = runCatching {
            runBlocking {
                client.putProgress(
                    baseUrl(),
                    "user",
                    "pass",
                    KoreaderPushProgress(
                        document = "hash-1",
                        percentage = 10.0,
                        progress = "p1",
                        device = "Leafline",
                        deviceId = "uuid",
                        timestamp = 1L
                    )
                )
            }
        }.exceptionOrNull()

        assertTrue(thrown is KoreaderUnknownBookException)
    }

    @Test
    fun `parseRemoteProgress tolerates missing fields`() {
        val parser = KoreaderSyncClient()

        val progress = parser.parseRemoteProgress("""{"percentage": 0.07}""")

        assertNull(progress.document)
        assertEquals(7.0, progress.percentage!!, 0.0001)
        assertNull(progress.progress)
        assertNull(progress.timestamp)
    }

    @Test
    fun `a percentage that is not a finite number reads as none`() {
        for (value in listOf("\"NaN\"", "\"Infinity\"", "\"-Infinity\"")) {
            val progress = KoreaderSyncClient().parseRemoteProgress("""{"percentage": $value, "progress": "x"}""")

            assertNull(progress.percentage)
        }
    }
}
