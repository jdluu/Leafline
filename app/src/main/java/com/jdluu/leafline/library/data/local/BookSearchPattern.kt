package com.jdluu.leafline.library.data.local

import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow

/**
 * Builds the `LIKE` patterns for library search. Every pattern escapes `%`, `_`
 * and the escape character itself with [ESCAPE_CHAR], so a query is matched
 * literally rather than as a wildcard.
 *
 * Authors and tags live in JSON array columns, so a query is also matched in
 * its JSON-encoded form, and in the HTML-escaped form older rows were written
 * with (`O'Brien` stored as `O'Brien`).
 */
object BookSearchPattern {
    const val ESCAPE_CHAR = '\\'

    private val legacyGson = Gson()

    /** Pattern for a plain text column such as the title or series. */
    fun plain(query: String): String = contains(query)

    /** Pattern for a JSON list column written by [Converters]. */
    fun json(query: String): String = contains(jsonBody(Converters.gson, query))

    /** Pattern for a JSON list column written with Gson's default HTML escaping. */
    fun legacyJson(query: String): String = contains(jsonBody(legacyGson, query))

    fun escapeLike(value: String): String = buildString(value.length) {
        for (c in value) {
            if (c == ESCAPE_CHAR || c == '%' || c == '_') append(ESCAPE_CHAR)
            append(c)
        }
    }

    private fun contains(value: String): String = "%" + escapeLike(value) + "%"

    /** The JSON string encoding of [query] without its surrounding quotes. */
    private fun jsonBody(gson: Gson, query: String): String = gson.toJson(query).let {
        it.substring(1, it.length - 1)
    }
}

/** Searches titles, series, authors, and tags for [query], matched literally. */
fun BookDao.searchBooks(query: String): Flow<List<BookEntity>> = searchBooksMatching(
    pattern = BookSearchPattern.plain(query),
    jsonPattern = BookSearchPattern.json(query),
    legacyJsonPattern = BookSearchPattern.legacyJson(query),
)
