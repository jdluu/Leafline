package com.jdluu.leafline.reader.font

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CustomFontInjectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun buildInjectionScriptReturnsNullForEmptyOrMissingFonts() {
        assertNull(CustomFontInjector.buildInjectionScript(emptyList()))
        val missing = CustomFont(
            name = "Missing",
            fileName = "missing.ttf",
            file = File(tempFolder.root, "missing.ttf")
        )
        assertNull(CustomFontInjector.buildInjectionScript(listOf(missing)))
    }

    @Test
    fun aFontIsDeclaredByUrlNotInlined() {
        val file = tempFolder.newFile("my_serif.ttf").apply { writeBytes(ByteArray(64 * 1024) { 7 }) }
        val css = CustomFontInjector.buildFontFacesCss(
            listOf(CustomFont(name = "My Serif", fileName = "my_serif.ttf", file = file))
        )
        assertEquals(
            "@font-face { font-family: 'My Serif'; src: url('https://readium_package/leafline-fonts/my_serif.ttf'); }",
            css
        )
        assertFalse(css.contains("base64"))
    }

    @Test
    fun aFontNameCannotEndTheCssString() {
        val file = tempFolder.newFile("odd.otf").apply { writeBytes(byteArrayOf(1)) }
        val css = CustomFontInjector.buildFontFacesCss(
            listOf(CustomFont(name = "It's\\odd\n", fileName = "odd.otf", file = file))
        )
        assertTrue(css, css.startsWith("@font-face { font-family: 'It\\'s\\\\odd'; "))
    }
}
