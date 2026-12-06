package com.jdluu.leafline.settings

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class OpenSourceLicencesTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun text(licence: Licence) =
        context.resources.openRawResource(licence.text).bufferedReader().use { it.readText() }

    @Test
    fun everyLicenceShipsItsFullText() {
        assertTrue(text(Licence.APACHE_2_0).contains("Apache License"))
        assertTrue(text(Licence.BSD_3_CLAUSE).contains("Copyright (c) 2017, Readium"))
        assertTrue(text(Licence.MIT).contains("Jonathan Hedley"))
        assertTrue(text(Licence.OFL_1_1).contains("SIL OPEN FONT LICENSE Version 1.1"))
        assertTrue(text(Licence.BITSTREAM_VERA).contains("Bitstream Vera Fonts Copyright"))
    }

    @Test
    fun componentNamesAreUniqueBecauseTheyKeyTheList() {
        val names = OPEN_SOURCE_COMPONENTS.map { it.name }
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun everyBundledFontIsCredited() {
        val names = OPEN_SOURCE_COMPONENTS.map { it.name }
        listOf("OpenDyslexic", "Accessible DfA", "iA Writer Duospace").forEach { font ->
            assertTrue("$font is missing", names.any { it.startsWith(font) })
        }
    }

    @Test
    fun reflowJoinsWrappedLinesButKeepsParagraphsListsAndRules() {
        val raw = "Copyright (c) 2017, Readium\nAll rights reserved\n\n" +
            "Redistribution and use are\n  permitted provided that:\n\n" +
            "* First condition\n  continues here.\n* Second condition.\n\n" +
            "-----\nSIL OPEN FONT LICENSE\n-----"

        assertEquals(
            "Copyright (c) 2017, Readium\nAll rights reserved\n\n" +
                "Redistribution and use are permitted provided that:\n\n" +
                "* First condition continues here.\n* Second condition.\n\n" +
                "-----\nSIL OPEN FONT LICENSE\n-----",
            reflowLicence(raw)
        )
    }

    @Test
    fun reflowKeepsEveryWordOfEachLicence() {
        Licence.entries.forEach { licence ->
            val original = text(licence)
            val words = { t: String -> t.split(Regex("\\s+")).filter { it.isNotEmpty() } }
            assertEquals(licence.name, words(original), words(reflowLicence(original)))
        }
    }
}
