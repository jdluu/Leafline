package com.jdluu.leafline.opds

import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.opds.model.OpdsBook

internal object OpdsLibraryMatch {

    fun isInLibrary(entry: OpdsBook, library: List<LibraryBook>): Boolean = find(entry, library) != null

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

    private fun authorsAgree(entryNames: Set<String>, libraryAuthors: List<String>): Boolean {
        val authors = libraryAuthors.map(::nameTokens).filter { it.isNotEmpty() }
        if (entryNames.isEmpty() || authors.isEmpty()) return true
        return authors.any { entryNames.containsAll(it) }
    }

    private fun nameTokens(name: String): Set<String> =
        name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
}
