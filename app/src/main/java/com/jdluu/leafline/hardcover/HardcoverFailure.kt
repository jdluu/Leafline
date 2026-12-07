package com.jdluu.leafline.hardcover

import com.jdluu.leafline.knownNetworkFailure

/** What went wrong talking to Hardcover, in terms a reader can act on. */
internal enum class HardcoverFailure {
    /** No connection, a timeout, or Hardcover could not be found. */
    UNREACHABLE,

    /** Hardcover answered 401: the token is wrong, expired, or revoked. */
    TOKEN_REJECTED,

    /** Hardcover answered 429 and wants Leafline to wait. */
    BUSY,

    /** Anything else; the caller shows its own fallback sentence. */
    OTHER
}

/**
 * Sorts [error] into a [HardcoverFailure]. Exception text such as "Hardcover returned
 * HTTP 401" or "Unable to resolve host api.hardcover.app" is meant for a log, not for
 * the reader.
 */
internal fun hardcoverFailureOf(error: Throwable): HardcoverFailure = when {
    error is HardcoverException && error.isUnauthorized -> HardcoverFailure.TOKEN_REJECTED
    error is HardcoverException && error.isRateLimited -> HardcoverFailure.BUSY
    knownNetworkFailure(error) != null -> HardcoverFailure.UNREACHABLE
    else -> HardcoverFailure.OTHER
}
