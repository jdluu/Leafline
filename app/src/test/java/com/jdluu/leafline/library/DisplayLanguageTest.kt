package com.jdluu.leafline.library

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class DisplayLanguageTest {
    private val previous = Locale.getDefault()

    @Before
    fun englishDevice() = Locale.setDefault(Locale.US)

    @After
    fun restore() = Locale.setDefault(previous)

    @Test
    fun knownCodeShowsLanguageName() {
        assertEquals("English", displayLanguage("en"))
        assertEquals("French", displayLanguage("fr-CA"))
    }

    @Test
    fun unknownCodeIsShownAsIs() {
        assertEquals("zz", displayLanguage("zz"))
    }
}
