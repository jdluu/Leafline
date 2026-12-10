package com.jdluu.leafline

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which intents from other apps hand Leafline a book to import and open. */
@RunWith(RobolectricTestRunner::class)
class IncomingEpubTest {

    private val book = Uri.parse("content://com.android.providers.downloads.documents/document/42")

    @Test
    fun openWithHandsOverTheDocument() {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(book, MainActivity.EPUB_MIME_TYPE)
        assertEquals(book, incomingEpubUri(intent))
    }

    @Test
    fun shareHandsOverTheStream() {
        val intent = Intent(Intent.ACTION_SEND)
            .setType(MainActivity.EPUB_MIME_TYPE)
            .putExtra(Intent.EXTRA_STREAM, book)
        assertEquals(book, incomingEpubUri(intent))
    }

    @Test
    fun aFilePathIsNotRead() {
        val intent = Intent(Intent.ACTION_VIEW).setData(Uri.parse("file:///sdcard/Download/book.epub"))
        assertNull(incomingEpubUri(intent))
    }

    @Test
    fun reopeningFromRecentsDoesNotImportAgain() {
        val intent = Intent(Intent.ACTION_VIEW)
            .setData(book)
            .addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(incomingEpubUri(intent))
    }

    @Test
    fun theLauncherAndTheHardcoverRedirectAreNotBooks() {
        assertNull(incomingEpubUri(Intent(Intent.ACTION_MAIN)))
        assertNull(incomingEpubUri(Intent(Intent.ACTION_VIEW, Uri.parse("com.jdluu.leafline:/oauth2/callback?code=x"))))
        assertNull(incomingEpubUri(null))
    }
}
