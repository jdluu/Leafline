package com.jdluu.leafline.opds

import java.net.URI

/**
 * Decides whether a catalog's credentials may accompany a request.
 *
 * Feeds routinely link covers and downloads on other hosts (CDNs, mirrors). Sending
 * the catalog's Basic or Bearer credentials there hands them to a server the reader
 * never trusted, so the header goes only to the catalog's own origin: same scheme,
 * host, and port.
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

    private data class Origin(val scheme: String, val host: String, val port: Int)

    private fun origin(url: String): Origin? = runCatching {
        val uri = URI(url.trim())
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val port = when {
            uri.port != -1 -> uri.port
            scheme == "https" -> 443
            scheme == "http" -> 80
            else -> return null
        }
        Origin(scheme, host, port)
    }.getOrNull()
}
