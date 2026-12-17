package com.jdluu.leafline.hardcover

import com.jdluu.leafline.knownNetworkFailure

internal enum class HardcoverFailure {
    UNREACHABLE,

    TOKEN_REJECTED,

    BUSY,

    OTHER
}

internal fun hardcoverFailureOf(error: Throwable): HardcoverFailure = when {
    error is HardcoverException && error.isUnauthorized -> HardcoverFailure.TOKEN_REJECTED
    error is HardcoverException && error.isRateLimited -> HardcoverFailure.BUSY
    knownNetworkFailure(error) != null -> HardcoverFailure.UNREACHABLE
    else -> HardcoverFailure.OTHER
}
