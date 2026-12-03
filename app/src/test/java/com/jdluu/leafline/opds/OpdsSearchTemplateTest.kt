package com.jdluu.leafline.opds

import org.junit.Assert.assertEquals
import org.junit.Test

class OpdsSearchTemplateTest {

    private fun expand(template: String) = OpdsSearchTemplate.expand(template, "a b&c")

    @Test
    fun openSearchTermsAreFilledInAPathOrAQuery() {
        assertEquals("https://x.org/s/a%20b%26c", expand("https://x.org/s/{searchTerms}"))
        assertEquals(
            "https://x.org/s?q=a%20b%26c&page=1&lang=",
            expand("https://x.org/s?q={searchTerms}&page={startPage}&lang={language?}")
        )
    }

    @Test
    fun uriTemplatesUseTheParameterThatMeansSearchWords() {
        assertEquals("https://x.org/s?query=a%20b%26c", expand("https://x.org/s{?title,query,author}"))
        assertEquals("https://x.org/s?v=2&q=a%20b%26c", expand("https://x.org/s?v=2{&q}"))
    }

    @Test
    fun anAddressWithoutAPlaceForTheWordsGetsOne() {
        assertEquals("https://x.org/s?q=a%20b%26c", expand("https://x.org/s"))
        assertEquals("https://x.org/s?v=2&q=a%20b%26c", expand("https://x.org/s?v=2"))
    }
}
