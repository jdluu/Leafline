package com.jdluu.leafline.opds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpdsFeedAddressTest {

    private fun kept(url: String) = assertEquals(url, OpdsFeedAddress.withoutSecrets(url))

    private fun leftOut(url: String) = assertNull(url, OpdsFeedAddress.withoutSecrets(url))

    @Test
    fun ordinaryAddressesAreUnchanged() {
        kept("https://books.example.org/opds")
        kept("http://192.168.1.20:8083/opds")
        kept("https://standardebooks.org/feeds/opds/new-releases")
        kept("https://example.org/opds?lang=en&page=2")
    }

    @Test
    fun keysInThePathAreLeftOut() {
        leftOut("https://kavita.example.org/api/opds/3f2504e0-4f89-41d3-9a0c-0305e82c3301")
        leftOut("https://example.org/opds/a1B2c3D4e5F6g7H8i9")
        leftOut("https://example.org/opds/token/short")
    }

    @Test
    fun keysInTheQueryAreLeftOut() {
        leftOut("https://example.org/opds?apiKey=abc")
        leftOut("https://example.org/opds?api_key=abc")
        leftOut("https://example.org/opds?x=3f2504e04f8941d39a0c0305e82c3301")
    }

    @Test
    fun aSignInBeforeTheHostIsRemoved() {
        assertEquals(
            "https://books.example.org/opds",
            OpdsFeedAddress.withoutSecrets("https://reader:hunter2@books.example.org/opds")
        )
    }

    @Test
    fun theFragmentIsRemoved() {
        assertEquals(
            "https://books.example.org/opds",
            OpdsFeedAddress.withoutSecrets("https://books.example.org/opds#secret")
        )
    }

    @Test
    fun unreadableAddressesAreLeftOut() {
        leftOut("not a url")
    }
}
