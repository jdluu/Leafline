package com.jdluu.leafline

import com.jdluu.leafline.library.LibraryBook
import java.io.File

/**
 * Import operation seam: turns an EPUB file already stored on disk into a
 * [LibraryBook], or null when parsing fails.
 *
 * Callers depend on this contract so tests and future import paths can
 * substitute implementations; the Readium-backed implementation owns
 * metadata parsing and cover extraction.
 */
interface EpubImporter {
    /** @throws DrmProtectedEpubException when the book is locked by DRM Leafline cannot open. */
    suspend fun importEpub(file: File, fileHash: String): LibraryBook?
}

/**
 * A well-formed EPUB whose content is locked by DRM, such as Adobe ADEPT from a store.
 * Readium can read its metadata but not its pages, so it must not join the library as a
 * book that fails every time it is opened. The message is the sentence a reader sees.
 */
class DrmProtectedEpubException : Exception("Protected by DRM, which Leafline can't open")
