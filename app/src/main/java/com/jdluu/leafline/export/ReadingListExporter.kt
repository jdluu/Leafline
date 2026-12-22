package com.jdluu.leafline.export

import com.jdluu.leafline.library.ReadingHistory
import com.jdluu.leafline.library.data.LibraryRepository
import com.jdluu.leafline.library.data.ReadingSessionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.ZoneId

class ReadingListExporter(
    private val libraryRepository: LibraryRepository,
    private val sessionRepository: ReadingSessionRepository,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun buildCsv(): ReadingListExport = withContext(ioDispatcher) {
        val books = libraryRepository.getAllBooks().first().sortedBy { it.title.lowercase() }
        val sessionsByBook = sessionRepository.getAllSessions().groupBy { it.bookId }
        val zoneId = zone()
        val entries = books.map { book ->
            val finishedAt = ReadingHistory.finishedAt(sessionsByBook[book.stableId].orEmpty(), book.lastReadAtEpochMillis)
            ReadingListCsv.entryFor(book, finishedAt, zoneId)
        }
        ReadingListExport(csv = ReadingListCsv.format(entries), bookCount = entries.size)
    }

    suspend fun write(csv: String, open: () -> OutputStream?) = withContext(ioDispatcher) {
        val stream = open() ?: throw IllegalStateException("No output stream")
        stream.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
    }

    companion object {
        const val FILE_NAME = "leafline-reading-list.csv"
        const val MIME_TYPE = "text/csv"
    }
}

data class ReadingListExport(val csv: String, val bookCount: Int)
