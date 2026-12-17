package com.jdluu.leafline

import java.io.FileNotFoundException

internal fun knownStorageFailure(error: Throwable): String? {
    val chain = generateSequence(error) { cause -> cause.cause?.takeIf { it !== cause } }.toList()
    val messages = chain.map { it.message.orEmpty() }
    return when {
        messages.any { it.contains("ENOSPC") || it.contains("No space left on device", ignoreCase = true) } ->
            "Your phone is out of storage. Free up some space and try again."
        messages.any { it.contains("EROFS") || it.contains("Read-only file system", ignoreCase = true) } ->
            "That location can't be written to. Choose another one."
        chain.any { it is SecurityException } ||
            messages.any { it.contains("EACCES") || it.contains("Permission denied", ignoreCase = true) } ->
            "Leafline isn't allowed to open that file or folder. Choose it again."
        chain.any { it is FileNotFoundException } || messages.any { it.contains("ENOENT") } ->
            "That file or folder is no longer there. Choose it again."
        else -> null
    }
}
