package com.jdluu.leafline

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class ReadiumEpubImporterTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun refusedEpubDoesNotKeepItsFileOpen() = runTest {
        val fdDir = File("/proc/self/fd")
        // Open descriptors are only listed on Linux, which is where CI runs.
        assumeTrue(fdDir.isDirectory)

        val epub = folder.newFile("no-package.epub")
        writeEpubWithoutPackage(epub)
        val importer = ReadiumEpubImporter(ApplicationProvider.getApplicationContext<Context>())

        assertNull(importer.importEpub(epub, fileHash = "hash"))

        val stillOpen = fdDir.listFiles().orEmpty().any { fd ->
            runCatching { Files.readSymbolicLink(fd.toPath()).toString() }.getOrNull() == epub.canonicalPath
        }
        assertFalse("the refused EPUB is still open", stillOpen)
    }

    /** A zip that sniffs as an EPUB but whose container points at a package that is missing. */
    private fun writeEpubWithoutPackage(target: File) {
        ZipOutputStream(target.outputStream()).use { zip ->
            val mimetype = "application/epub+zip".toByteArray()
            zip.putNextEntry(ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimetype.size.toLong()
                crc = CRC32().apply { update(mimetype) }.value
            })
            zip.write(mimetype)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write(
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/missing.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray()
            )
            zip.closeEntry()
        }
    }
}
