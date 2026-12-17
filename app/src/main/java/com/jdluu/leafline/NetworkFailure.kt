package com.jdluu.leafline

internal fun knownNetworkFailure(error: Throwable): String? {
    var cause: Throwable? = error
    while (cause != null) {
        when (cause) {
            is java.net.UnknownHostException ->
                return "Couldn't find this server. Check the address and your connection."
            is java.net.SocketTimeoutException ->
                return "The server took too long to answer. Try again."
            is java.net.ConnectException, is java.net.NoRouteToHostException ->
                return "Couldn't reach the server. Check that it's running and that this phone can reach it."
            is javax.net.ssl.SSLHandshakeException, is javax.net.ssl.SSLPeerUnverifiedException ->
                return "The server's security certificate isn't trusted, so Leafline didn't connect."
        }
        cause = cause.cause?.takeIf { it !== cause }
    }
    return null
}
