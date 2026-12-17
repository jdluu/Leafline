package com.jdluu.leafline.reader.render

enum class RendererRecovery {
    Reopen,

    Close,
}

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
