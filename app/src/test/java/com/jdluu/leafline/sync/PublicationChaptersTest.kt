package com.jdluu.leafline.sync

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PublicationChaptersTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val fixture = File("src/androidTest/assets/test-book.epub").absoluteFile

    @Test
    fun `finds the chapter of a saved position`() {
        assertEquals(0, indexOf(fixture, "OEBPS/ch1.xhtml"))
        assertEquals(1, indexOf(fixture, "OEBPS/ch2.xhtml"))
    }

    @Test
    fun `a page outside the reading order still counts, as it does in KOReader`() {
        val book = epub(
            """<item id="cover" href="cover.xhtml" media-type="application/xhtml+xml"/>
               <item id="one" href="text/chapter%20one.xhtml" media-type="application/xhtml+xml"/>
               <item id="two" href="text/two.xhtml" media-type="application/xhtml+xml"/>""",
            """<itemref idref="cover" linear="no"/>
               <itemref idref="one"/>
               <itemref idref="two"/>"""
        )

        assertEquals(1, indexOf(book, "OPS/text/chapter%20one.xhtml"))
        assertEquals(2, indexOf(book, "OPS/text/two.xhtml"))
    }

    @Test
    fun `names the element at the top of the page, or the chapter start when it is not there`() {
        assertEquals("/body/DocFragment[2]/body[1]/p[1]", positionOf(fixture, "OEBPS/ch2.xhtml", "/p[1]"))
        assertEquals("/body/DocFragment[2].0", positionOf(fixture, "OEBPS/ch2.xhtml", "/p[9999]"))
        assertEquals("/body/DocFragment[2].0", positionOf(fixture, "OEBPS/ch2.xhtml", null))
        assertNull(positionOf(fixture, "OEBPS/other.xhtml", "/p[1]"))
    }

    @Test
    fun `an unknown chapter, position or file has no index`() {
        assertNull(indexOf(fixture, "OEBPS/other.xhtml"))
        assertNull(runBlocking { PublicationChapters.chapterIndexOf(fixture, "not a locator") })
        assertNull(indexOf(File(tempFolder.root, "gone.epub"), "OEBPS/ch1.xhtml"))
        val notAZip = tempFolder.newFile("broken.epub").apply { writeText("not a zip") }
        assertNull(indexOf(notAZip, "OEBPS/ch1.xhtml"))
    }

    @Test(timeout = 10_000)
    fun `a package file that declares entities is not expanded until memory runs out`() {
        val entities = buildString {
            append("<!ENTITY a0 \"lollollollollollollollollollol\">")
            for (i in 1..9) append("<!ENTITY a$i \"" + "&a${i - 1};".repeat(10) + "\">")
        }
        val book = epub(
            """<item id="one" href="one.xhtml" media-type="application/xhtml+xml"/>""",
            """<itemref idref="one"/>""",
            doctype = "\n<!DOCTYPE package [$entities]>"
        )

        assertNull(indexOf(book, "OPS/one.xhtml"))
    }

    private fun positionOf(file: File, href: String, path: String?): String? = runBlocking {
        val place = path?.let { ""","koreaderPath":"$it"""" }.orEmpty()
        PublicationChapters.koreaderPositionOf(
            file,
            """{"href":"$href","type":"application/xhtml+xml","locations":{"progression":0.5$place}}"""
        )
    }

    private fun indexOf(file: File, href: String): Int? = runBlocking {
        PublicationChapters.chapterIndexOf(
            file,
            """{"href":"$href","type":"application/xhtml+xml","locations":{"progression":0.5}}"""
        )
    }

    private fun epub(manifest: String, spine: String, doctype: String = ""): File {
        val file = tempFolder.newFile("book.epub")
        ZipOutputStream(file.outputStream()).use { zip ->
            fun put(path: String, text: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
            put("mimetype", "application/epub+zip")
            put(
                "META-INF/container.xml",
                """<?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles><rootfile full-path="OPS/package.opf" media-type="application/oebps-package+xml"/></rootfiles>
                </container>"""
            )
            put(
                "OPS/package.opf",
                """<?xml version="1.0"?>$doctype
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
                  <metadata><title>${if (doctype.isEmpty()) "Book" else "&a8;"}</title></metadata>
                  <manifest>$manifest</manifest>
                  <spine>$spine</spine>
                </package>"""
            )
        }
        return file
    }
}
