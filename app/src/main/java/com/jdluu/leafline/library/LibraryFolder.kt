package com.jdluu.leafline.library

data class LibraryFolder(
    val uri: String,
    val label: String?,
    val accessible: Boolean
)

interface FolderMetadata {
    fun labelFor(uri: String): String?

    fun exists(uri: String): Boolean = true

    fun hasPersistedReadGrant(uri: String): Boolean

    fun releasePersistedReadGrant(uri: String)
}

internal fun folderNameFromTreeDocumentId(documentId: String): String? =
    documentId.substringAfter(':', documentId)
        .trimEnd('/')
        .substringAfterLast('/')
        .takeIf { it.isNotBlank() }
