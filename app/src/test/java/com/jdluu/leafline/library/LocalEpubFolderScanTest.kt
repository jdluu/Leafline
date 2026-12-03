package com.jdluu.leafline.library

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** Scans a folder tree served by a stand-in for the system's document provider. */
@RunWith(RobolectricTestRunner::class)
class LocalEpubFolderScanTest {

    private val resolver = ApplicationProvider.getApplicationContext<android.app.Application>().contentResolver
    private lateinit var provider: FakeDocuments

    @Before
    fun setUp() {
        provider = Robolectric.buildContentProvider(FakeDocuments::class.java).create(AUTHORITY).get()
    }

    @Test
    fun `finds EPUBs at every depth and skips other files`() {
        provider.children = mapOf(
            "root" to listOf("top.epub", "notes.txt", "austen/"),
            "root/austen" to listOf("Emma.EPUB", "novels/"),
            "root/austen/novels" to listOf("persuasion.epub", "cover.jpg")
        )

        assertEquals(
            listOf("root/austen/Emma.EPUB", "root/austen/novels/persuasion.epub", "root/top.epub"),
            scan()
        )
    }

    @Test
    fun `a folder named like an EPUB is searched, not imported`() {
        provider.children = mapOf(
            "root" to listOf("unpacked.epub/"),
            "root/unpacked.epub" to listOf("inner.epub")
        )

        assertEquals(listOf("root/unpacked.epub/inner.epub"), scan())
    }

    @Test
    fun `one unreadable folder does not hide the others`() {
        provider.children = mapOf(
            "root" to listOf("private/", "shared/"),
            "root/shared" to listOf("book.epub")
        )
        provider.unreadable = setOf("root/private")

        assertEquals(listOf("root/shared/book.epub"), scan())
    }

    @Test
    fun `an address that is not a folder finds nothing`() {
        assertTrue(LocalEpubDocumentScanner.scanTree(resolver, Uri.parse("content://$AUTHORITY/x")).isEmpty())
    }

    private fun scan(): List<String> =
        LocalEpubDocumentScanner.scanTree(resolver, DocumentsContract.buildTreeDocumentUri(AUTHORITY, "root"))
            .map(DocumentsContract::getDocumentId)

    /** Folders are listed with a trailing slash. Document ids are paths. */
    class FakeDocuments : ContentProvider() {
        var children: Map<String, List<String>> = emptyMap()
        var unreadable: Set<String> = emptySet()

        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            val parent = DocumentsContract.getDocumentId(uri)
            if (parent in unreadable) throw SecurityException("No access to $parent")
            val cursor = MatrixCursor(
                arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
            )
            children[parent].orEmpty().forEach { entry ->
                val name = entry.removeSuffix("/")
                val mime = if (entry.endsWith("/")) Document.MIME_TYPE_DIR else "application/octet-stream"
                cursor.addRow(arrayOf("$parent/$name", name, mime))
            }
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    }

    private companion object {
        const val AUTHORITY = "com.jdluu.leafline.test.documents"
    }
}
