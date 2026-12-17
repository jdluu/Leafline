package com.jdluu.leafline.library

import com.jdluu.leafline.library.data.Collection

internal fun collectionNameTaken(
    name: String,
    collections: List<Collection>,
    excludingId: Long? = null
): Boolean {
    val wanted = name.trim()
    if (wanted.isEmpty()) return false
    return collections.any { it.id != excludingId && it.name.trim().equals(wanted, ignoreCase = true) }
}
