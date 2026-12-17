package com.jdluu.leafline.reader.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 10 * 60 * 1000L
    }
}
