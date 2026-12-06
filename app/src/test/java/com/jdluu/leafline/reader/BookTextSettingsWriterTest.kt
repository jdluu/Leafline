package com.jdluu.leafline.reader

import com.jdluu.leafline.library.data.BookTextSettings
import com.jdluu.leafline.library.data.BookTextSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookTextSettingsWriterTest {

    private class FakeRepository : BookTextSettingsRepository {
        val rows = mutableMapOf<String, BookTextSettings>()
        val writes = mutableListOf<BookTextSettings?>()
        override suspend fun get(bookId: String) = rows[bookId]
        override suspend fun set(bookId: String, settings: BookTextSettings?) {
            writes += settings
            if (settings == null) rows.remove(bookId) else rows[bookId] = settings
        }
        override suspend fun getAll(): Map<String, BookTextSettings> = rows
    }

    @Test
    fun `only the latest pending write lands`() {
        val scope = TestScope(StandardTestDispatcher())
        val repository = FakeRepository()
        val writer = BookTextSettingsWriter(scope, repository)

        writer.write("book", BookTextSettings(fontSize = 1.2))
        writer.write("book", BookTextSettings(fontSize = 1.4))
        writer.write("book", null)
        writer.write("book", BookTextSettings(fontSize = 1.8))
        scope.advanceUntilIdle()

        assertEquals(listOf(BookTextSettings(fontSize = 1.8)), repository.writes)
    }

    @Test
    fun `a write made just before closing still lands`() {
        val scope = TestScope(StandardTestDispatcher())
        val repository = FakeRepository()
        val writer = BookTextSettingsWriter(scope, repository)

        writer.write("book", BookTextSettings(fontSize = 1.2))
        writer.close()
        writer.write("book", BookTextSettings(fontSize = 2.0))
        scope.advanceUntilIdle()

        assertEquals(BookTextSettings(fontSize = 1.2), repository.rows["book"])
    }
}
