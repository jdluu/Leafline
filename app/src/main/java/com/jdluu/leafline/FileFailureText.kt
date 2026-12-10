package com.jdluu.leafline

import android.content.res.Resources

/**
 * What a reader is told when reading or writing a file they chose failed: the cause in
 * plain words when it is one they can act on, otherwise a sentence that says what to try.
 * Never the system's own message, which names errno codes and provider classes.
 */
internal fun Resources.fileFailureText(error: Throwable): String =
    knownStorageFailure(error) ?: getString(R.string.file_failure_try_again)
