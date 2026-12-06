package com.jdluu.leafline.reader.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Notices when nobody has touched the open book for [timeoutMillis]. A reader left
 * on the table should neither keep the screen awake nor go on counting reading time,
 * so [onIdle] fires once, given the time of the last activity, and [onActive] fires
 * when activity comes back.
 */
class ReaderIdleTimer(
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
    private val onIdle: (lastActivityAtMillis: Long) -> Unit,
    private val onActive: () -> Unit
) {
    var isIdle: Boolean = false
        private set

    private var job: Job? = null

    /** Records a touch, key press, or page change, and restarts the countdown. */
    fun onActivity() {
        if (isIdle) {
            isIdle = false
            onActive()
        }
        val lastActivity = clock()
        job?.cancel()
        job = scope.launch {
            delay(timeoutMillis)
            isIdle = true
            onIdle(lastActivity)
        }
    }

    /** Stops counting, for when the reader leaves the screen; the lifecycle takes over. */
    fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        /** Long enough for a slow page, short enough not to drain a forgotten phone. */
        const val DEFAULT_TIMEOUT_MILLIS = 10 * 60 * 1000L
    }
}
