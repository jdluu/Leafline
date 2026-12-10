package com.jdluu.leafline.reader.render

/** What the reader does after the process that draws its pages has gone. */
enum class RendererRecovery {
    /** Reopen the reader at the same place. */
    Reopen,

    /** Close the reader: the page crashed its renderer again straight after reopening. */
    Close,
}

/**
 * Chooses how the reader recovers when its page renderer has gone.
 *
 * Android kills the renderer to free memory, and reopening is always right then. A renderer
 * that crashed again within [repeatWindowMillis] of the last reopen is crashing on the page
 * itself, so reopening would only loop.
 */
fun rendererRecovery(
    crashed: Boolean,
    nowMillis: Long,
    lastReopenMillis: Long?,
    repeatWindowMillis: Long = REPEAT_WINDOW_MILLIS,
): RendererRecovery {
    val repeated = lastReopenMillis != null && nowMillis - lastReopenMillis < repeatWindowMillis
    return if (crashed && repeated) RendererRecovery.Close else RendererRecovery.Reopen
}

const val REPEAT_WINDOW_MILLIS = 30_000L
