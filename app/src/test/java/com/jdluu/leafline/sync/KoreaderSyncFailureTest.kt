package com.jdluu.leafline.sync

import java.io.IOException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Test

class KoreaderSyncFailureTest {

    @Test
    fun `an address without its scheme asks for the full address`() {
        assertEquals(
            "Enter the server's full address, starting with http:// or https://.",
            koreaderSyncFailure(KoreaderInvalidAddressException())
        )
    }

    @Test
    fun `a refused login points at the username and password`() {
        assertEquals(
            "The server didn't accept this username and password. Check them in Settings.",
            koreaderSyncFailure(KoreaderSyncException("Auth failed with HTTP 403", 403))
        )
    }

    @Test
    fun `a book the server does not hold keeps its place on the phone`() {
        assertEquals(
            "The sync server doesn't have this book, so its place stays on this phone.",
            koreaderSyncFailure(KoreaderUnknownBookException())
        )
    }

    @Test
    fun `a missing endpoint says the address is not a sync server`() {
        assertEquals(
            "The server answered, but not as a KOReader sync server. Check the full address.",
            koreaderSyncFailure(KoreaderSyncException("Auth failed with HTTP 404", 404))
        )
    }

    @Test
    fun `a server error never shows the status code`() {
        assertEquals(
            "The sync server had a problem. Try again later.",
            koreaderSyncFailure(KoreaderSyncException("Auth failed with HTTP 502", 502))
        )
    }

    @Test
    fun `an unreadable answer asks to check the address`() {
        assertEquals(
            "The sync server sent an answer Leafline doesn't understand. Check the address.",
            koreaderSyncFailure(KoreaderSyncException("Malformed progress response"))
        )
    }

    @Test
    fun `network failures keep their own plain wording`() {
        assertEquals(
            "Couldn't find this server. Check the address and your connection.",
            koreaderSyncFailure(IOException("lookup", UnknownHostException("sync.example")))
        )
    }

    @Test
    fun `anything else never shows the exception's text`() {
        assertEquals(
            "Couldn't reach the sync server. Check the address and your connection.",
            koreaderSyncFailure(IllegalStateException("okhttp3 internal detail"))
        )
    }
}
