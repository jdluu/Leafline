package com.jdluu.leafline

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** How a request to open a book reaches the task's one reader. */
@RunWith(RobolectricTestRunner::class)
class ReaderLaunchTest {

    @Test
    fun openingABookReusesTheReaderAlreadyInTheTask() {
        val intent = ReaderActivity.newIntent(ApplicationProvider.getApplicationContext(), "/data/books/a.epub")
        val reuse = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        assertEquals(reuse, intent.flags and reuse)
    }

    @Test
    fun theSameBookOrNoBookKeepsTheOpenReader() {
        assertFalse(ReaderActivity.opensAnotherBook("/data/books/a.epub", "/data/books/a.epub"))
        assertFalse(ReaderActivity.opensAnotherBook("/data/books/a.epub", "/data/books/./a.epub"))
        assertFalse(ReaderActivity.opensAnotherBook("/data/books/a.epub", null))
        assertFalse(ReaderActivity.opensAnotherBook("/data/books/a.epub", ""))
    }

    @Test
    fun anotherBookReplacesTheOpenReader() {
        assertTrue(ReaderActivity.opensAnotherBook("/data/books/a.epub", "/data/books/b.epub"))
        assertTrue(ReaderActivity.opensAnotherBook(null, "/data/books/b.epub"))
    }
}
