package com.jdluu.leafline.library

import java.text.Normalizer
import java.util.Locale

/**
 * Whether a book matches what the reader typed in the library search. Case and accents are
 * ignored in every script, so "bronte" finds "Brontë" and "émile" finds "ÉMILE"; the query
 * otherwise matches literally, anywhere in the title, an author, or the series.
 */
internal object LibrarySearch {

    private val COMBINING_MARKS = Regex("\\p{Mn}+")

    fun fold(text: String): String =
        COMBINING_MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")
            .lowercase(Locale.ROOT)

    fun matches(book: LibraryBook, query: String): Boolean {
        val needle = fold(query.trim())
        if (needle.isEmpty()) return true
        return fold(book.title).contains(needle) ||
            book.authors.any { fold(it).contains(needle) } ||
            book.series?.let { fold(it).contains(needle) } == true
    }
}
