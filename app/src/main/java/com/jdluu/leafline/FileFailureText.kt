package com.jdluu.leafline

import android.content.res.Resources

internal fun Resources.fileFailureText(error: Throwable): String =
    knownStorageFailure(error) ?: getString(R.string.file_failure_try_again)
