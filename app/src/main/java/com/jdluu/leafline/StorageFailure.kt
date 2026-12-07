package com.jdluu.leafline

import java.io.FileNotFoundException

/**
 * The sentence a reader sees when a file could not be read or written for a reason they
 * can act on, or null when [error] is something else. The system reports these as
 * "ENOSPC (No space left on device)" or "Permission Denial: ...", which tell a reader
 * nothing about what to do.
 */
internal fun knownStorageFailure(error: Throwable): String? {
    // The most specific cause anywhere in the chain wins, so a full phone is never
    // reported as a missing file just because it was wrapped in one.
    val chain = generateSequence(error) { cause -> cause.cause?.takeIf { it !== cause } }.toList()
    val messages = chain.map { it.message.orEmpty() }
    return when {
        messages.any { it.contains("ENOSPC") || it.contains("No space left on device", ignoreCase = true) } ->
            "Your phone is out of storage. Free up some space and try again."
        messages.any { it.contains("EROFS") || it.contains("Read-only file system", ignoreCase = true) } ->
            "That location can't be written to. Choose another one."
        chain.any { it is SecurityException } ||
            messages.any { it.contains("EACCES") || it.contains("Permission denied", ignoreCase = true) } ->
            "Leafline no longer has access to that file or folder. Choose it again."
        chain.any { it is FileNotFoundException } || messages.any { it.contains("ENOENT") } ->
            "That file or folder is no longer there. Choose it again."
        else -> null
    }
}
