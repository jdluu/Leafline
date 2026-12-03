package com.jdluu.leafline.library.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomBookDataSourcePublicationTest {

    private lateinit var database: LeaflineDatabase
    private lateinit var dataSource: RoomBookDataSource

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, LeaflineDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dataSource = RoomBookDataSource(database)
    }

    @After
    fun teardown() {
        database.close()
    }

    private fun book(identifier: String?, hash: String, addedAt: Long) = LibraryBook(
        stableId = BookIdentity.from(identifier, hash),
        title = "Title $hash",
        authors = listOf("Author"),
        language = "en",
        description = null,
        publisher = null,
        publishedAtEpochMillis = null,
        filePath = "/books/$hash.epub",
        fileHash = hash,
        addedAtEpochMillis = addedAt,
        pageCount = null
    )

    @Test
    fun `the newest copy of the publication is found`() = runTest {
        dataSource.insert(book("urn:isbn:1", "aaa", addedAt = 1L))
        dataSource.insert(book("urn:isbn:1", "bbb", addedAt = 2L))
        dataSource.insert(book("urn:isbn:2", "ccc", addedAt = 3L))

        assertEquals("bbb", dataSource.getBookByPublication("urn:isbn:1")?.fileHash)
        assertEquals("ccc", dataSource.getBookByPublication("urn:isbn:2")?.fileHash)
    }

    @Test
    fun `wildcards, case and longer identifiers do not match another publication`() = runTest {
        dataSource.insert(book("id_1%", "aaa", addedAt = 1L))
        dataSource.insert(book("ID-12", "bbb", addedAt = 2L))
        dataSource.insert(book("id-1:x", "ccc", addedAt = 3L))
        dataSource.insert(book(null, "ddd", addedAt = 4L))

        assertNull(dataSource.getBookByPublication("id-1"))
        assertNull(dataSource.getBookByPublication("id-12"))
        assertEquals("aaa", dataSource.getBookByPublication("id_1%")?.fileHash)
        assertEquals("bbb", dataSource.getBookByPublication("ID-12")?.fileHash)
    }
}
