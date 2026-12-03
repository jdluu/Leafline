package com.jdluu.leafline.reader.search

import org.readium.r2.shared.publication.Locator

/** Maps a Readium search locator into a UI row model. */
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

    /** Derives a short section label from the locator title, falling back to href. */
    fun sectionTitle(title: String?, href: String): String? {
        if (!title.isNullOrBlank()) return title
        val fileName = href.substringAfterLast('/')
        return fileName.ifEmpty { null }
    }

    /**
     * Shortens the text before a match to its last words. The row shows three lines, and
     * the engine's full lead-in could fill them and push the match out of sight.
     */
    fun leadIn(before: String): String {
        if (before.length <= MAX_LEAD_IN) return before
        val tail = before.takeLast(MAX_LEAD_IN)
        // Start at a word. Text without spaces, such as Japanese, is cut where it is.
        val start = tail.indexOfFirst { it.isWhitespace() }
        return "\u2026" + if (start in 0 until tail.lastIndex) tail.substring(start + 1) else tail
    }

    /** Fits on the first two lines, also with large text. */
    private const val MAX_LEAD_IN = 40
}
