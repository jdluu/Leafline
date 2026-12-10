package com.jdluu.leafline.opds

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Decides whether a catalog's credentials may accompany a request.
 *
 * Feeds routinely link covers and downloads on other hosts (CDNs, mirrors). Sending
 * the catalog's Basic or Bearer credentials there hands them to a server the reader
 * never trusted, so the header goes only to the catalog's own origin: same scheme,
 * host, and port.
 *
 * Addresses are read by the parser that sends the request, so the origin checked here is
 * the one the request goes to. It also accepts a search template's `{searchTerms}`.
 */
object OpdsAuthScope {

    fun headerFor(requestUrl: String?, catalogUrl: String?, authHeader: String?): String? {
        if (authHeader.isNullOrBlank() || requestUrl.isNullOrBlank() || catalogUrl.isNullOrBlank()) {
            return null
        }
        val request = origin(requestUrl) ?: return null
        val catalog = origin(catalogUrl) ?: return null
        return if (request == catalog) authHeader else null
    }

    /** True when both addresses name the same scheme, host and port. */
    fun sameOrigin(first: String, second: String): Boolean {
        val a = origin(first) ?: return false
        return a == origin(second)
    }

    private data class Origin(val scheme: String, val host: String, val port: Int)

    private fun origin(url: String): Origin? =
        url.toHttpUrlOrNull()?.let { Origin(it.scheme, it.host, it.port) }
}
