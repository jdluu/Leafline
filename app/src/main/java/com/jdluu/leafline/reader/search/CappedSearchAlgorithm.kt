package com.jdluu.leafline.reader.search

import java.util.Locale
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.services.search.SearchService
import org.readium.r2.shared.publication.services.search.StringSearchService

/**
 * Keeps only the first [maxRanges] matches in each chapter.
 *
 * Readium builds a snippet for every match in a chapter before it returns that chapter's
 * page, so a one-letter query in a long chapter would spend minutes and hundreds of
 * megabytes on matches nobody reads. [BookSearcher] stops at the same limit across the book.
 */
@OptIn(ExperimentalReadiumApi::class)
class CappedSearchAlgorithm(
    private val delegate: StringSearchService.Algorithm,
    // One past the limit, so a chapter with more matches than the limit still says so.
    private val maxRanges: Int = BookSearcher.MAX_RESULTS + 1,
) : StringSearchService.Algorithm {

    override val options: SearchService.Options get() = delegate.options

    override suspend fun findRanges(
        query: String,
        options: SearchService.Options,
        text: String,
        locale: Locale,
    ): List<IntRange> = delegate.findRanges(query, options, text, locale).take(maxRanges)
}
