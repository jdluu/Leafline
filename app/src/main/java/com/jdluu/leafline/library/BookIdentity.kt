package com.jdluu.leafline.library

object BookIdentity {
    private const val IDENTIFIER_PREFIX = "identifier:"
    private const val HASH_MARKER = ":hash:"

    fun from(identifier: String?, fileHash: String): String {
        val normalizedIdentifier = identifier?.trim()
        return if (normalizedIdentifier.isNullOrBlank()) {
            "hash:$fileHash"
        } else {
            "$IDENTIFIER_PREFIX$normalizedIdentifier$HASH_MARKER$fileHash"
        }
    }

    fun publicationPrefix(identifier: String): String = "$IDENTIFIER_PREFIX$identifier$HASH_MARKER"

    fun publicationOf(stableId: String): String? {
        if (!stableId.startsWith(IDENTIFIER_PREFIX)) return null
        val end = stableId.lastIndexOf(HASH_MARKER)
        if (end <= IDENTIFIER_PREFIX.length) return null
        return stableId.substring(IDENTIFIER_PREFIX.length, end).takeIf { it.isNotBlank() }
    }
}
