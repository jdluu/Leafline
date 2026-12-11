package com.jdluu.leafline.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StagingFileSweepTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val now = 10_000_000_000L
    private val hour = 60 * 60 * 1000L

    private fun file(name: String, ageMillis: Long): File =
        File(folder.root, name).apply {
            writeText("x")
            setLastModified(now - ageMillis)
        }

    @Test
    fun deletesAbandonedPickerCopiesAndDownloads() {
        val picker = file("saf-import-123.epub", 2 * hour)
        val download = file("Some_Book_1700000000.epub.downloading", 2 * hour)

        assertEquals(2, StagingFileSweep.sweep(folder.root, now))
        assertFalse(picker.exists())
        assertFalse(download.exists())
    }

    @Test
    fun keepsFilesStillBeingWritten() {
        val picker = file("saf-import-123.epub", 5 * 60 * 1000L)
        val download = file("Some_Book.epub.downloading", 0)

        assertEquals(0, StagingFileSweep.sweep(folder.root, now))
        assertTrue(picker.exists())
        assertTrue(download.exists())
    }

    @Test
    fun neverTouchesLibraryBooksOrFolders() {
        val book = file("Alice.epub", 30 * 24 * hour)
        val lookalike = file("saf-import-notes.txt", 30 * 24 * hour)
        val covers = File(folder.root, "covers.downloading").apply { mkdirs(); setLastModified(now - 2 * hour) }
        val nested = File(folder.root, "fonts").apply { mkdirs() }
        val nestedStage = File(nested, "saf-import-1.epub").apply { writeText("x"); setLastModified(now - 2 * hour) }

        assertEquals(0, StagingFileSweep.sweep(folder.root, now))
        assertTrue(book.exists())
        assertTrue(lookalike.exists())
        assertTrue(covers.isDirectory)
        assertTrue(nestedStage.exists())
    }

    @Test
    fun missingDirectoryIsANoOp() {
        assertEquals(0, StagingFileSweep.sweep(File(folder.root, "absent"), now))
    }
}
