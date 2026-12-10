package com.jdluu.leafline

import java.net.URI

/**
 * Whether a password or token sent to [url] crosses a network unencrypted.
 *
 * True for an `http://` address outside the reader's own network. Home servers such as
 * Calibre-Web are often plain HTTP on the local network, where that is a fair trade, so
 * loopback, private and link-local addresses, single-label host names, and `.local`,
 * `.lan`, and `.home.arpa` names are left alone. Anything that cannot be parsed is too:
 * the field's own validation reports that.
 */
internal fun sendsCredentialsInTheClear(url: String): Boolean {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    if (!uri.scheme.equals("http", ignoreCase = true)) return false
    val host = uri.host?.lowercase()?.removeSurrounding("[", "]") ?: return false
    return !isLocalHost(host)
}

private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home.arpa", ".localhost")

private fun isLocalHost(host: String): Boolean {
    if (host == "localhost" || LOCAL_SUFFIXES.any { host.endsWith(it) }) return true
    ipv4(host)?.let { (a, b) ->
        return a == 10 || a == 127 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254) ||
            (a == 100 && b in 64..127) // carrier-grade NAT, which Tailscale uses
    }
    if (':' in host) {
        // IPv6: loopback, link-local fe80::/10, and unique-local fc00::/7.
        return host == "::1" || host.startsWith("fe8") || host.startsWith("fe9") ||
            host.startsWith("fea") || host.startsWith("feb") ||
            host.startsWith("fc") || host.startsWith("fd")
    }
    // A name without a dot only resolves on the local network (a router or hosts entry).
    return '.' !in host
}

/** The first two octets of a dotted IPv4 address, or null when [host] is not one. */
private fun ipv4(host: String): Pair<Int, Int>? {
    val parts = host.split('.')
    if (parts.size != 4) return null
    val octets = parts.map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return null }
    return octets[0] to octets[1]
}
