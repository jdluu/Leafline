package com.jdluu.leafline

import com.jdluu.leafline.library.LibraryBook
import java.io.File

interface EpubImporter {
    suspend fun importEpub(file: File, fileHash: String): LibraryBook?
}

/**
 * A well-formed EPUB whose content is locked by DRM, such as Adobe ADEPT from a store.
 * Readium can read its metadata but not its pages, so it must not join the library as a
 * book that fails every time it is opened. The message is the sentence a reader sees.
 */
class DrmProtectedEpubException : Exception("Protected by DRM, which Leafline can't open")
