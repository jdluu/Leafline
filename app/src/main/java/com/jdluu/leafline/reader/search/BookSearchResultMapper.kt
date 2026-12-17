package com.jdluu.leafline.reader.search

import org.readium.r2.shared.publication.Locator

object BookSearchResultMapper {

    fun map(
        id: Int,
        href: String,
        title: String?,
        before: String?,
        match: String?,
        after: String?,
        locatorJson: String
    ): BookSearchResult {
        return BookSearchResult(
            id = id,
            sectionTitle = sectionTitle(title, href),
            excerptBefore = leadIn(before.orEmpty()),
            excerptMatch = match.orEmpty(),
            excerptAfter = after.orEmpty(),
            locatorJson = locatorJson
        )
    }

    fun sectionTitle(title: String?, href: String): String? {
        if (!title.isNullOrBlank()) return title
        val fileName = href.substringAfterLast('/')
        return fileName.ifEmpty { null }
    }

    fun leadIn(before: String): String {
        if (before.length <= MAX_LEAD_IN) return before
        val tail = before.takeLast(MAX_LEAD_IN)
        val start = tail.indexOfFirst { it.isWhitespace() }
        return "\u2026" + if (start in 0 until tail.lastIndex) tail.substring(start + 1) else tail
    }

    private const val MAX_LEAD_IN = 40
}
