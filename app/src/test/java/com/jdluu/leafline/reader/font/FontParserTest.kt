package com.jdluu.leafline.reader.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.charset.StandardCharsets

class FontParserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `extractFontName returns null for non-existent or tiny files`() {
        val nonExistent = File(tempFolder.root, "nope.ttf")
        assertNull(FontParser.extractFontName(nonExistent))

        val tiny = tempFolder.newFile("tiny.ttf")
        tiny.writeBytes(byteArrayOf(1, 2, 3))
        assertNull(FontParser.extractFontName(tiny))
    }

    @Test
    fun `extractFontName returns null for invalid sfnt header`() {
        val invalid = tempFolder.newFile("invalid.ttf")
        invalid.writeBytes(ByteArray(64) { 0 })
        assertNull(FontParser.extractFontName(invalid))
    }

    @Test
    fun `extractFontName parses Windows UTF-16BE font family name`() {
        val fontFile = tempFolder.newFile("custom.ttf")
        val fontName = "Literata Custom"
        val fontBytes = buildMinimalTtf(fontName, platformId = 3, nameId = 1)
        fontFile.writeBytes(fontBytes)

        val extracted = FontParser.extractFontName(fontFile)
        assertEquals(fontName, extracted)
    }

    @Test
    fun `a family name cannot carry markup into the page`() {
        val fontFile = tempFolder.newFile("hostile.ttf")
        fontFile.writeBytes(buildMinimalTtf("Evil\"; } </style><script>x()</script>", platformId = 3, nameId = 1))

        assertEquals("Evil; } /stylescriptx()/script", FontParser.extractFontName(fontFile))
    }

    @Test
    fun `plainFamilyName keeps ordinary names and drops empty ones`() {
        assertEquals("Literata Custom", FontParser.plainFamilyName("  Literata\tCustom "))
        assertEquals("Noto Serif CJK", FontParser.plainFamilyName("Noto Serif CJK"))
        assertEquals(null, FontParser.plainFamilyName("\"<>\u0000"))
        assertEquals(64, FontParser.plainFamilyName("a".repeat(500))!!.length)
    }

    @Test
    fun `extractFontName parses Macintosh ISO-8859-1 font family name`() {
        val fontFile = tempFolder.newFile("custom_mac.otf")
        val fontName = "Atkinson Custom"
        val fontBytes = buildMinimalTtf(fontName, platformId = 1, nameId = 1)
        fontFile.writeBytes(fontBytes)

        val extracted = FontParser.extractFontName(fontFile)
        assertEquals(fontName, extracted)
    }

    @Test
    fun `extractFontName prioritizes typographic family over family name`() {
        val fontFile = tempFolder.newFile("multi_name.ttf")
        val regularName = "MyFont Regular"
        val typoName = "MyFont Typo"

        val stringBytesRegular = regularName.toByteArray(StandardCharsets.UTF_16BE)
        val stringBytesTypo = typoName.toByteArray(StandardCharsets.UTF_16BE)

        val stringStorage = stringBytesRegular + stringBytesTypo

        val baos = ByteArrayOutputStream()
        val out = DataOutputStream(baos)

        out.writeInt(0x00010000)
        out.writeShort(1)
        out.writeShort(16)
        out.writeShort(0)
        out.writeShort(0)

        val nameTableOffset = 12 + 16
        val nameTableLength = 6 + (2 * 12) + stringStorage.size
        out.writeInt(0x6E616D65)
        out.writeInt(0)
        out.writeInt(nameTableOffset)
        out.writeInt(nameTableLength)

        out.writeShort(0)
        out.writeShort(2)
        out.writeShort(6 + 24)

        out.writeShort(3)
        out.writeShort(1)
        out.writeShort(0x0409)
        out.writeShort(1)
        out.writeShort(stringBytesRegular.size)
        out.writeShort(0)

        out.writeShort(3)
        out.writeShort(1)
        out.writeShort(0x0409)
        out.writeShort(16)
        out.writeShort(stringBytesTypo.size)
        out.writeShort(stringBytesRegular.size)

        out.write(stringStorage)
        out.flush()

        fontFile.writeBytes(baos.toByteArray())

        val extracted = FontParser.extractFontName(fontFile)
        assertEquals(typoName, extracted)
    }

    @Test
    fun `isFont accepts TrueType and OpenType headers and nothing else`() {
        fun file(bytes: ByteArray) = File.createTempFile("font", ".bin").apply { writeBytes(bytes); deleteOnExit() }
        assertTrue(FontParser.isFont(file(byteArrayOf(0, 1, 0, 0) + ByteArray(12))))
        assertTrue(FontParser.isFont(file("OTTO".toByteArray() + ByteArray(12))))
        assertFalse(FontParser.isFont(file("PK\u0003\u0004mimetype".toByteArray() + ByteArray(12))))
        assertFalse(FontParser.isFont(file(byteArrayOf(0, 1, 0, 0))))
    }

    private fun buildMinimalTtf(fontName: String, platformId: Int, nameId: Int): ByteArray {
        val stringBytes = if (platformId == 1) {
            fontName.toByteArray(StandardCharsets.ISO_8859_1)
        } else {
            fontName.toByteArray(StandardCharsets.UTF_16BE)
        }

        val baos = ByteArrayOutputStream()
        val out = DataOutputStream(baos)

        out.writeInt(0x00010000)
        out.writeShort(1)
        out.writeShort(16)
        out.writeShort(0)
        out.writeShort(0)

        val nameTableOffset = 12 + 16
        val nameTableLength = 6 + 12 + stringBytes.size
        out.writeInt(0x6E616D65)
        out.writeInt(0)
        out.writeInt(nameTableOffset)
        out.writeInt(nameTableLength)

        out.writeShort(0)
        out.writeShort(1)
        out.writeShort(6 + 12)

        out.writeShort(platformId)
        out.writeShort(1)
        out.writeShort(0x0409)
        out.writeShort(nameId)
        out.writeShort(stringBytes.size)
        out.writeShort(0)

        out.write(stringBytes)
        out.flush()

        return baos.toByteArray()
    }
}
