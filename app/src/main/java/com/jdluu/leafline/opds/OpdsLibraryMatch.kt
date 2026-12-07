package com.jdluu.leafline.opds

import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.opds.model.OpdsBook

/**
 * Whether a catalog entry is a book the reader already has, which hides its
 * "Get EPUB" button.
 *
 * The entry's identifier is the strongest signal: Calibre and most servers publish
 * the EPUB's own identifier, so it survives a title the reader edited. Without that,
 * the title has to match and so do the authors, when both sides name any; a title
 * alone would mark every "Persuasion" in a catalog as added once one was.
 */
internal object OpdsLibraryMatch {

    fun isInLibrary(entry: OpdsBook, library: List<LibraryBook>): Boolean = find(entry, library) != null

    /** The reader's copy of [entry], which "Open in reader" opens; null when they have none. */
    fun find(entry: OpdsBook, library: List<LibraryBook>): LibraryBook? {
        val entryId = entry.id.trim()
        if (entryId.isNotEmpty()) {
            library.firstOrNull { BookIdentity.publicationOf(it.stableId) == entryId }?.let { return it }
        }
        val title = entry.title.trim().lowercase()
        val entryNames = nameTokens(entry.author.orEmpty())
        return library.firstOrNull { book ->
            book.title.trim().lowercase() == title && authorsAgree(entryNames, book.authors)
        }
    }

    /**
     * The catalog joins its authors into one string, sometimes "Last, First", so a
     * library author matches when every word of their name appears in it.
     */
    private fun authorsAgree(entryNames: Set<String>, libraryAuthors: List<String>): Boolean {
        val authors = libraryAuthors.map(::nameTokens).filter { it.isNotEmpty() }
        if (entryNames.isEmpty() || authors.isEmpty()) return true
        return authors.any { entryNames.containsAll(it) }
    }

    private fun nameTokens(name: String): Set<String> =
        name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
}
