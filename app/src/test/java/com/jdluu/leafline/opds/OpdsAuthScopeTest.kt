package com.jdluu.leafline.opds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpdsAuthScopeTest {

    private val header = "Basic dXNlcjpwYXNz"
    private val catalog = "https://books.example.org/opds"

    @Test
    fun sameOriginGetsTheHeader() {
        assertEquals(header, OpdsAuthScope.headerFor("https://books.example.org/download/1.epub", catalog, header))
    }

    @Test
    fun defaultPortMatchesExplicitPort() {
        assertEquals(header, OpdsAuthScope.headerFor("https://books.example.org:443/cover.jpg", catalog, header))
    }

    @Test
    fun hostIsCaseInsensitive() {
        assertEquals(header, OpdsAuthScope.headerFor("https://BOOKS.example.org/cover.jpg", catalog, header))
    }

    @Test
    fun otherHostGetsNothing() {
        assertNull(OpdsAuthScope.headerFor("https://cdn.example.net/cover.jpg", catalog, header))
    }

    @Test
    fun subdomainIsAnotherOrigin() {
        assertNull(OpdsAuthScope.headerFor("https://evil.books.example.org/cover.jpg", catalog, header))
    }

    @Test
    fun downgradeToHttpGetsNothing() {
        assertNull(OpdsAuthScope.headerFor("http://books.example.org/download/1.epub", catalog, header))
    }

    @Test
    fun differentPortGetsNothing() {
        assertNull(OpdsAuthScope.headerFor("https://books.example.org:8443/cover.jpg", catalog, header))
    }

    @Test
    fun malformedOrMissingUrlsGetNothing() {
        assertNull(OpdsAuthScope.headerFor("not a url", catalog, header))
        assertNull(OpdsAuthScope.headerFor(null, catalog, header))
        assertNull(OpdsAuthScope.headerFor("https://books.example.org/x", null, header))
    }

    @Test
    fun searchTemplateOnTheCatalogOriginGetsTheHeader() {
        assertEquals(
            header,
            OpdsAuthScope.headerFor("https://books.example.org/search?q={searchTerms}", catalog, header)
        )
        assertEquals(
            header,
            OpdsAuthScope.headerFor("https://books.example.org/search/{searchTerms}", catalog, header)
        )
    }

    @Test
    fun searchTemplateOnAnotherHostGetsNothing() {
        assertNull(OpdsAuthScope.headerFor("https://example.net/search?q={searchTerms}", catalog, header))
    }

    @Test
    fun hostNamedOnlyInTheUserInfoGetsNothing() {
        assertNull(OpdsAuthScope.headerFor("https://books.example.org@example.net/x", catalog, header))
        assertNull(OpdsAuthScope.headerFor("https://example.net\\@books.example.org/x", catalog, header))
    }

    @Test
    fun noCredentialsMeansNoHeader() {
        assertNull(OpdsAuthScope.headerFor("https://books.example.org/x", catalog, null))
    }
}
