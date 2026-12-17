package com.jdluu.leafline.sync

import com.jdluu.leafline.knownNetworkFailure

/**
 * What a reader is told when talking to the sync server failed: what happened and what to
 * do about it, never the client's own wording such as "Auth failed with HTTP 500".
 */
internal fun koreaderSyncFailure(error: Throwable): String {
    knownNetworkFailure(error)?.let { return it }
    val syncError = generateSequence(error) { cause -> cause.cause?.takeIf { it !== cause } }
        .filterIsInstance<KoreaderSyncException>()
        .firstOrNull()
    return when {
        syncError is KoreaderUnknownBookException ->
            "The sync server doesn't have this book, so its place stays on this phone."
        syncError is KoreaderInvalidAddressException ->
            "Enter the server's full address, starting with http:// or https://."
        syncError?.statusCode == 401 || syncError?.statusCode == 403 ->
            "The server didn't accept this username and password. Check them in Settings."
        syncError?.statusCode == 404 ->
            "The server answered, but not as a KOReader sync server. Check the full address."
        syncError?.statusCode?.let { it in 500..599 } == true ->
            "The sync server had a problem. Try again later."
        syncError != null ->
            "The sync server sent an answer Leafline doesn't understand. Check the address."
        else ->
            "Couldn't reach the sync server. Check the address and your connection."
    }
}
