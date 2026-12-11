package com.jdluu.leafline

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class EpubXmlNestingTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val levels = 10_000

    private fun nav(levels: Int) =
        """<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">""" +
            """<head><title>Contents</title></head><body><nav epub:type="toc">""" +
            """<ol><li><a href="c.xhtml">C</a>""".repeat(levels) + "</li></ol>".repeat(levels) +
            "</nav></body></html>"

    private fun ncx(levels: Int) =
        """<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><navMap>""" +
            """<navPoint id="p"><navLabel><text>C</text></navLabel><content src="c.xhtml"/>""".repeat(levels) +
            "</navPoint>".repeat(levels) + "</navMap></ncx>"

    private fun chapter(levels: Int) =
        """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>c</title></head><body>""" +
            "<div>".repeat(levels) + "<p>Text.</p>" + "</div>".repeat(levels) + "</body></html>"

    private fun epub(
        name: String,
        navName: String = "nav doc.xhtml",
        nav: String = nav(1),
        ncx: String = ncx(1),
        chapter: String = chapter(1)
    ): File {
        val file = folder.newFile(name)
        ZipOutputStream(file.outputStream()).use { zip ->
            val mimetype = "application/epub+zip".toByteArray()
            zip.putNextEntry(ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimetype.size.toLong()
                crc = CRC32().apply { update(mimetype) }.value
            })
            zip.write(mimetype)
            zip.closeEntry()
            fun put(path: String, text: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
            put(
                "META-INF/container.xml",
                """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">""" +
                    """<rootfiles><rootfile full-path="OEBPS/package.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
            )
            // The nav document is named with a space, escaped in the manifest, and with an
            // extension that does not say XML, so only the manifest leads to it.
            put(
                "OEBPS/package.opf",
                """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">""" +
                    """<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">urn:test:$name</dc:identifier>""" +
                    """<dc:title>Nested</dc:title><dc:language>en</dc:language></metadata><manifest>""" +
                    """<item id="nav" href="${navName.replace(" ", "%20")}" media-type="application/xhtml+xml" properties="nav"/>""" +
                    """<item id="toc" href="toc.ncx" media-type="application/x-dtbncx+xml"/>""" +
                    """<item id="c" href="c.xhtml" media-type="application/xhtml+xml"/></manifest>""" +
                    """<spine toc="toc"><itemref idref="c"/></spine></package>"""
            )
            put("OEBPS/$navName", nav)
            put("OEBPS/toc.ncx", ncx)
            put("OEBPS/c.xhtml", chapter)
        }
        return file
    }

    @Test
    fun anOrdinaryBookPasses() {
        assertFalse(EpubXmlNesting.tooDeep(epub("plain.epub")))
    }

    @Test
    fun aDeeplyNestedContentsPageIsSpottedThroughTheManifest() {
        assertTrue(EpubXmlNesting.tooDeep(epub("deep-nav.epub", nav = nav(levels))))
        assertTrue(EpubXmlNesting.tooDeep(epub("deep-ncx.epub", ncx = ncx(levels))))
    }

    @Test
    fun aDeeplyNestedChapterIsLeftToTheRenderer() {
        assertFalse(EpubXmlNesting.tooDeep(epub("deep-chapter.epub", chapter = chapter(levels))))
    }

    @Test
    fun aFileThatIsNotAZipIsNotCalledNested() {
        val notZip = folder.newFile("not.epub").apply { writeText("hello") }
        assertFalse(EpubXmlNesting.tooDeep(notZip))
    }

    @Test
    fun importRefusesADeeplyNestedContentsPageInsteadOfOverflowing() = runTest {
        val importer = ReadiumEpubImporter(ApplicationProvider.getApplicationContext<Context>())
        // Before the check, Readium's contents parser overflowed the stack on this book.
        assertNull(importer.importEpub(epub("import-deep.epub", nav = nav(levels)), fileHash = "deep"))
        assertNotNull(importer.importEpub(epub("import-plain.epub"), fileHash = "plain"))
    }
}
