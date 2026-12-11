package com.jdluu.leafline.reader.font

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FontStoreTest {

    private lateinit var context: Context
    private lateinit var fontStore: FontStore

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val fontsDir = File(context.filesDir, "fonts")
        fontsDir.deleteRecursively()
        fontStore = FontStore(context)
    }

    @Test
    fun `getCustomFonts is empty initially`() {
        assertTrue(fontStore.getCustomFonts().isEmpty())
    }

    @Test
    fun `deleteFont removes font and metadata`() {
        val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
        val fontFile = File(fontsDir, "test.ttf").apply { writeText("dummy font data") }

        val font = CustomFont("Test Font", "test.ttf", fontFile)
        assertTrue(fontStore.deleteFont(font))
        assertTrue(!fontFile.exists())
        assertTrue(fontStore.getCustomFonts().isEmpty())
    }

    @Test
    fun `findByName matches case insensitively`() {
        val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
        val fontFile = File(fontsDir, "bookerly.ttf").apply { writeText("dummy") }

        val found = fontStore.findByName("bookerly")
        assertNotNull(found)
        assertEquals("bookerly", found?.name)
    }

    @Test
    fun `importFont keeps a TrueType font`() {
        val source = tempFolder.newFile("My Font.ttf").apply {
            writeBytes(byteArrayOf(0, 1, 0, 0) + ByteArray(12))
        }

        val font = fontStore.importFont(Uri.fromFile(source), "My Font.ttf").getOrThrow()

        assertEquals("My_Font.ttf", font.fileName)
        assertTrue(font.file.isFile)
        assertEquals(listOf(font.fileName), fontStore.getCustomFonts().map { it.fileName })
    }

    @Test
    fun `importFont refuses a file that is not a font and keeps nothing`() {
        val epub = tempFolder.newFile("book.epub").apply { writeText("PK\u0003\u0004mimetypeapplication/epub+zip") }

        val result = fontStore.importFont(Uri.fromFile(epub), "book.epub")

        assertTrue(result.isFailure)
        assertTrue(fontStore.getCustomFonts().isEmpty())
        assertTrue(File(context.filesDir, "fonts").listFiles { f -> f.name.endsWith(".ttf") }.isNullOrEmpty())
    }

    @Test
    fun `importFont keeps nothing when the copy fails partway`() {
        val uri = Uri.parse("content://com.example.fonts/broken.ttf")
        val failing = object : java.io.InputStream() {
            private var served = 0
            override fun read(): Int {
                if (served >= 4096) throw java.io.IOException("provider went away")
                // A TrueType header first, so the failure comes mid-copy, not at the check.
                return if (served++ == 1) 1 else 0
            }
        }
        org.robolectric.Shadows.shadowOf(context.contentResolver).registerInputStream(uri, failing)

        val result = fontStore.importFont(uri, "broken.ttf")

        assertTrue(result.isFailure)
        assertTrue(fontStore.getCustomFonts().isEmpty())
    }

    /** Serves [header], then zeros up to [length] bytes in all, counting what was read. */
    private class LongStream(private val header: ByteArray, private val length: Long) : java.io.InputStream() {
        var served = 0L
        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (served >= length) return -1
            val n = minOf(len.toLong(), length - served).toInt()
            for (i in 0 until n) b[off + i] = header.getOrElse((served + i).toInt()) { 0 }
            served += n
            return n
        }
    }

    @Test
    fun `importFont turns a document away by its first bytes without copying it`() {
        val uri = Uri.parse("content://com.example.docs/movie.ttf")
        val video = LongStream("\u0000\u0000\u0000\u0018ftypmp42".toByteArray(), 512L * 1024 * 1024)
        org.robolectric.Shadows.shadowOf(context.contentResolver).registerInputStream(uri, video)

        assertTrue(fontStore.importFont(uri, "movie.ttf").isFailure)
        assertTrue("read ${video.served} bytes", video.served <= 4)
        assertTrue(fontStore.getCustomFonts().isEmpty())
    }

    @Test
    fun `importFont refuses a file larger than any font and keeps nothing`() {
        val uri = Uri.parse("content://com.example.fonts/huge.ttf")
        val huge = LongStream(byteArrayOf(0, 1, 0, 0), FontStore.MAX_FONT_BYTES + 1)
        org.robolectric.Shadows.shadowOf(context.contentResolver).registerInputStream(uri, huge)

        assertTrue(fontStore.importFont(uri, "huge.ttf").isFailure)
        assertTrue(fontStore.getCustomFonts().isEmpty())
        assertTrue(File(context.filesDir, "fonts").listFiles { f -> f.name.endsWith(".ttf") }.isNullOrEmpty())
    }
}
