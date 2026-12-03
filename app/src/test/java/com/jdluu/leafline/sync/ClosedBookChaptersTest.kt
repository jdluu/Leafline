package com.jdluu.leafline.sync

import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClosedBookChaptersTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val chapters = ClosedBookChapters(ApplicationProvider.getApplicationContext<android.app.Application>())
    private val fixture = File("src/androidTest/assets/test-book.epub").absoluteFile

    @Test
    fun `finds the chapter of a saved position`() {
        assertEquals(0, indexOf(fixture, "OEBPS/ch1.xhtml"))
        assertEquals(1, indexOf(fixture, "OEBPS/ch2.xhtml"))
    }

    @Test
    fun `an unknown chapter, position or file has no index`() {
        assertNull(indexOf(fixture, "OEBPS/other.xhtml"))
        assertNull(runBlocking { chapters.chapterIndexOf(fixture.path, "not a locator") })
        assertNull(indexOf(File(tempFolder.root, "gone.epub"), "OEBPS/ch1.xhtml"))
    }

    private fun indexOf(file: File, href: String): Int? = runBlocking {
        chapters.chapterIndexOf(
            file.path,
            """{"href":"$href","type":"application/xhtml+xml","locations":{"progression":0.5}}"""
        )
    }
}
