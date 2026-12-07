package com.jdluu.leafline

/**
 * The sentence a reader sees when the phone has run out of storage, or null when
 * [error] is something else. The system reports it as "ENOSPC (No space left on
 * device)", which tells a reader nothing about what to do.
 */
internal fun knownStorageFailure(error: Throwable): String? {
    var cause: Throwable? = error
    while (cause != null) {
        val message = cause.message.orEmpty()
        if (message.contains("ENOSPC") || message.contains("No space left on device", ignoreCase = true)) {
            return "Your phone is out of storage. Free up some space and try again."
        }
        cause = cause.cause?.takeIf { it !== cause }
    }
    return null
}
