package com.jdluu.leafline.reader.search

import java.util.Locale
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.services.search.SearchService
import org.readium.r2.shared.publication.services.search.StringSearchService

@OptIn(ExperimentalReadiumApi::class)
class CappedSearchAlgorithmTest {

    private val naive = StringSearchService.NaiveAlgorithm()

    @Test
    fun `keeps the first matches of a chapter up to the limit`() = runTest {
        val capped = CappedSearchAlgorithm(naive, maxRanges = 3)

        val ranges = capped.findRanges("e", SearchService.Options(), "eeeeeeeeee", Locale.ENGLISH)

        assertEquals(listOf(0..0, 1..1, 2..2), ranges)
    }

    @Test
    fun `passes every match through when a chapter has fewer than the limit`() = runTest {
        val capped = CappedSearchAlgorithm(naive, maxRanges = 3)

        val ranges = capped.findRanges("e", SearchService.Options(), "tree", Locale.ENGLISH)

        assertEquals(listOf(2..2, 3..3), ranges)
    }

    @Test
    fun `offers the options of the algorithm it wraps`() {
        assertEquals(naive.options, CappedSearchAlgorithm(naive).options)
    }
}
