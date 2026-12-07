package com.jdluu.leafline.library

import com.jdluu.leafline.library.data.Collection

/**
 * True when another collection already has [name], ignoring case and surrounding
 * spaces, the same way adding a book to a new collection joins "Sci-Fi" for "sci-fi".
 * [excludingId] is the collection being renamed, so keeping its own name is allowed.
 */
internal fun collectionNameTaken(
    name: String,
    collections: List<Collection>,
    excludingId: Long? = null
): Boolean {
    val wanted = name.trim()
    if (wanted.isEmpty()) return false
    return collections.any { it.id != excludingId && it.name.trim().equals(wanted, ignoreCase = true) }
}
