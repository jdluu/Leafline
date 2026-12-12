package com.jdluu.leafline.reader.session

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Closes a book's file a moment after the reader that showed it is gone.
 *
 * The reader's WebView fetches chapters from the open book on its own threads, and a
 * fetch can still be running while the reader is torn down, as on a rotation. Closing
 * the book then makes that fetch throw on a thread nobody catches, which ends the app.
 * Waiting [GRACE_MILLIS] lets such fetches finish; the file is still closed, so a
 * recreated reader, which opens its own copy, leaks no file descriptor.
 */
internal object DeferredClose {
    const val GRACE_MILLIS = 2_000L

    fun schedule(
        scope: CoroutineScope,
        close: () -> Unit,
        onError: (Exception) -> Unit = {},
        graceMillis: Long = GRACE_MILLIS
    ): Job = scope.launch {
        delay(graceMillis)
        try {
            close()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(e)
        }
    }
}
