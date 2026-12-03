package com.jdluu.leafline.reader.search

import java.util.Locale
import java.util.regex.Pattern
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.search.SearchService
import org.readium.r2.shared.publication.services.search.StringSearchService
import org.readium.r2.shared.publication.services.search.searchServiceFactory

/**
 * Readium's text search plus regular expressions, which its own algorithms ignore.
 * Plain searches go to [textSearch] unchanged.
 */
@OptIn(ExperimentalReadiumApi::class)
class RegexSearchAlgorithm(
    private val textSearch: StringSearchService.Algorithm = StringSearchService.IcuAlgorithm()
) : StringSearchService.Algorithm {

    override val options: SearchService.Options =
        textSearch.options.copy(regularExpression = false)

    override suspend fun findRanges(
        query: String,
        options: SearchService.Options,
        text: String,
        locale: Locale
    ): List<IntRange> {
        if (options.regularExpression != true) {
            return textSearch.findRanges(query, options, text, locale)
        }
        val flags = if (options.caseSensitive == true) 0 else Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        val expression = if (options.wholeWord == true) "\\b(?:$query)\\b" else query
        val matcher = Pattern.compile(expression, flags).matcher(text)
        val ranges = mutableListOf<IntRange>()
        try {
            while (matcher.find()) {
                coroutineContext.ensureActive()
                // A pattern such as "x*" also matches nothing, between every two letters.
                if (matcher.end() > matcher.start()) ranges += matcher.start() until matcher.end()
            }
        } catch (e: StackOverflowError) {
            // Reported as a failed search; an Error would take the app down.
            throw IllegalStateException("The expression is too complex", e)
        }
        return ranges
    }
}

/** Gives the publication a search service that supports every option in the search sheet. */
@OptIn(ExperimentalReadiumApi::class)
fun Publication.Builder.useRegexSearch() {
    servicesBuilder.searchServiceFactory =
        StringSearchService.createDefaultFactory(searchAlgorithm = RegexSearchAlgorithm())
}
