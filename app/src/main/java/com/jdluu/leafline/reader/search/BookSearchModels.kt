package com.jdluu.leafline.reader.search

data class SearchOptions(
    val caseSensitive: Boolean = false,
    val wholeWord: Boolean = false,
    val chapterHref: String? = null
)

data class BookSearchResult(
    val id: Int,
    val sectionTitle: String?,
    val excerptBefore: String,
    val excerptMatch: String,
    val excerptAfter: String,
    val locatorJson: String
)

sealed interface BookSearchStatus {
    data object Idle : BookSearchStatus
    data object Searching : BookSearchStatus
    data class Completed(val resultCount: Int, val reachedLimit: Boolean = false) : BookSearchStatus
    data class Failed(val message: String) : BookSearchStatus
}

data class BookSearchState(
    val query: String? = null,
    val options: SearchOptions = SearchOptions(),
    val status: BookSearchStatus = BookSearchStatus.Idle,
    val results: List<BookSearchResult> = emptyList()
)

object BookSearchQuery {
    private val whitespaceRuns = Regex("\\s+")

    fun normalize(raw: String): String? {
        val normalized = raw.trim().replace(whitespaceRuns, " ")
        return normalized.ifEmpty { null }
    }

}
