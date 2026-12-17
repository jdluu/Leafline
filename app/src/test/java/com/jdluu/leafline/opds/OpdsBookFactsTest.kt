package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.ui.bookFacts
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class OpdsBookFactsTest {

    @Test
    fun factsJoinWhatTheCatalogGave() {
        val book = OpdsBook(id = "1", title = "T", publisher = "Blue Box Press", publishedYear = 2020, language = "en")
        assertEquals("Blue Box Press · 2020 · English", bookFacts(book, Locale.US))
    }

    @Test
    fun missingFactsAreLeftOut() {
        assertEquals("Português", bookFacts(OpdsBook(id = "1", title = "T", language = "pt-BR"), Locale.forLanguageTag("pt-BR")))
        assertEquals("", bookFacts(OpdsBook(id = "1", title = "T")))
    }
}
