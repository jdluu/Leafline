package com.jdluu.leafline.reader.search

import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.services.search.SearchService
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalReadiumApi::class)
@RunWith(RobolectricTestRunner::class)
class RegexSearchAlgorithmTest {

    @Test
    fun `an expression too complex for the chapter is an exception, not a crash`() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                RegexSearchAlgorithm().findRanges(
                    query = "(a|b)*c",
                    options = SearchService.Options(regularExpression = true),
                    text = "ab".repeat(500_000),
                    locale = Locale.ENGLISH
                )
            }
        }
    }
}
