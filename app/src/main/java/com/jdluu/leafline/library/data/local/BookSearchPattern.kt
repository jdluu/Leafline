package com.jdluu.leafline.library.data.local

import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow

object BookSearchPattern {
    const val ESCAPE_CHAR = '\\'

    private val legacyGson = Gson()

    fun plain(query: String): String = contains(query)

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

    private fun jsonBody(gson: Gson, query: String): String = gson.toJson(query).let {
        it.substring(1, it.length - 1)
    }
}

fun BookDao.searchBooks(query: String): Flow<List<BookEntity>> = searchBooksMatching(
    pattern = BookSearchPattern.plain(query),
    jsonPattern = BookSearchPattern.json(query),
    legacyJsonPattern = BookSearchPattern.legacyJson(query),
)
