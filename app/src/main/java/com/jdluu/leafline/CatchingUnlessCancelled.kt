package com.jdluu.leafline

import kotlinx.coroutines.CancellationException

/**
 * [runCatching] for coroutine code: a failure becomes a [Result], but cancellation is rethrown,
 * so work whose screen or scope has gone away stops instead of being counted as a failure.
 */
internal inline fun <T> runCatchingUnlessCancelled(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}
