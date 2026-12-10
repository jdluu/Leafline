package com.jdluu.leafline.opds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsErrorMessageTest {

    @Test
    fun `401 explains that the catalog needs credentials`() {
        val message = opdsHttpErrorMessage(401, "")
        assertTrue(message.contains("needs a sign-in", ignoreCase = true))
        assertTrue(message.endsWith("(HTTP 401)"))
    }

    @Test
    fun `403 is treated as an authentication problem`() {
        val message = opdsHttpErrorMessage(403, "Forbidden")
        assertTrue(message.contains("needs a sign-in", ignoreCase = true))
    }

    @Test
    fun `404 mentions a moved feed`() {
        val message = opdsHttpErrorMessage(404, "")
        assertTrue(message.contains("may have moved", ignoreCase = true))
    }

    @Test
    fun `server errors ask the reader to retry later`() {
        val message = opdsHttpErrorMessage(503, "")
        assertTrue(message.contains("try again later", ignoreCase = true))
        assertTrue(message.endsWith("(HTTP 503)"))
    }

    @Test
    fun `a blank server message never yields a dangling colon`() {
        val message = opdsHttpErrorMessage(418, "")
        assertFalse(message.contains(": ("))
        assertTrue(message.contains("HTTP 418"))
    }

    @Test
    fun `a useful server message is preserved`() {
        assertEquals("Gone fishing (HTTP 410)", opdsHttpErrorMessage(410, "Gone fishing"))
    }

    @Test
    fun `a missing download names the book's file, not the catalog, with no prefix`() {
        assertEquals(
            "The catalog doesn't have this book's file anymore. Refresh the catalog and try again. (HTTP 404)",
            opdsHttpErrorMessage(404, "", download = true)
        )
    }

    @Test
    fun `an auth error sends the reader to edit the catalog, not add it again`() {
        val message = opdsHttpErrorMessage(401, "")
        assertTrue(message.contains("Edit the catalog to add your username and password"))
        assertFalse(message.contains("Add it again"))
    }

    @Test
    fun `a rejected sign-in says so instead of asking for one`() {
        val message = opdsHttpErrorMessage(401, "", signedIn = true)
        assertTrue(message.contains("didn't accept your sign-in"))
        assertFalse(message.contains("needs a sign-in"))
        assertTrue(message.endsWith("(HTTP 401)"))
    }

    @Test
    fun `the status code splits off the sentence`() {
        val (detail, code) = splitHttpStatus("This catalog needs a sign-in (HTTP 401)")
        assertEquals("This catalog needs a sign-in", detail)
        assertEquals("HTTP 401", code)
    }

    @Test
    fun `a message with no status code keeps its text and reports none`() {
        val (detail, code) = splitHttpStatus("  Gone fishing  ")
        assertEquals("Gone fishing", detail)
        assertEquals(null, code)
    }

    @Test
    fun `a stale download prefix survives the split`() {
        val (detail, code) = splitHttpStatus("Catalog not found (HTTP 404)")
        assertEquals("Catalog not found", detail)
        assertEquals("HTTP 404", code)
    }

    @Test
    fun `an unknown host is named in plain words, not the exception text`() {
        val message = opdsFailureMessage(
            java.net.UnknownHostException("Unable to resolve host \"x.invalid\": No address associated with hostname")
        )
        assertEquals("Couldn't find this server. Check the address and your connection.", message)
    }

    @Test
    fun `a timeout asks the reader to try again`() {
        val message = opdsFailureMessage(java.net.SocketTimeoutException("timeout"))
        assertTrue(message!!.contains("too long", ignoreCase = true))
    }

    @Test
    fun `a refused connection points at the server being unreachable`() {
        val message = opdsFailureMessage(java.net.ConnectException("Failed to connect to /192.168.1.5:8083"))
        assertTrue(message!!.startsWith("Couldn't reach the server"))
    }

    @Test
    fun `an untrusted certificate says why Leafline did not connect`() {
        val message = opdsFailureMessage(javax.net.ssl.SSLHandshakeException("PKIX path building failed"))
        assertTrue(message!!.contains("certificate", ignoreCase = true))
    }

    @Test
    fun `a wrapped network failure is still recognized`() {
        val wrapped = java.io.IOException("call failed", java.net.UnknownHostException("x"))
        assertTrue(opdsFailureMessage(wrapped)!!.startsWith("Couldn't find this server"))
    }

    @Test
    fun `a library's own message never reaches the reader, since it can carry the address`() {
        val leaky = java.io.IOException("unexpected end of stream on http://books.example/opds?apikey=secret")
        assertEquals(null, opdsFailureMessage(leaky))
        assertEquals(null, opdsFailureMessage(IllegalStateException("Expected BEGIN_OBJECT at path \$")))
    }

    @Test
    fun `an HTTP message is passed through unchanged`() {
        val http = opdsHttpErrorMessage(404, "")
        assertEquals(http, opdsFailureMessage(OpdsReadableException(http)))
    }

    @Test
    fun `a search that is not found blames the search, not the catalog`() {
        val error = OpdsReadableException(opdsHttpErrorMessage(404, "Not Found"))
        assertEquals(
            "This catalog's search isn't working. You can still browse the catalog. (HTTP 404)",
            opdsSearchFailureMessage(error)
        )
    }

    @Test
    fun `other search failures keep the catalog's wording`() {
        val error = OpdsReadableException(opdsHttpErrorMessage(503, ""))
        assertEquals(opdsFailureMessage(error), opdsSearchFailureMessage(error))
    }
}
