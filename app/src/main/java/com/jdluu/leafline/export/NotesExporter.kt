package com.jdluu.leafline.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.jdluu.leafline.R
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.data.AnnotationRepository
import com.jdluu.leafline.library.data.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

/**
 * Service coordinating data gathering and exporting of books, annotations, and notes.
 */
class NotesExporter(
    private val libraryRepository: LibraryRepository,
    private val annotationRepository: AnnotationRepository
) {

    suspend fun getExportDataForBook(book: LibraryBook): BookExportData = withContext(Dispatchers.IO) {
        val annotations = annotationRepository.getAnnotations(book.stableId)
        val collections = libraryRepository.getCollectionsForBook(book.stableId).first().map { it.name }
        BookExportData(book, annotations, collections)
    }

    suspend fun getAllExportData(includeEmptyBooks: Boolean = false): List<BookExportData> = withContext(Dispatchers.IO) {
        val allBooks = libraryRepository.getAllBooks().first()
        val allAnnotations = annotationRepository.getAllAnnotations()
        val annotationsByBook = allAnnotations.groupBy { it.bookId }

        allBooks.mapNotNull { book ->
            val bookAnnotations = annotationsByBook[book.stableId] ?: emptyList()
            if (!includeEmptyBooks && bookAnnotations.isEmpty()) {
                null
            } else {
                val collections = libraryRepository.getCollectionsForBook(book.stableId).first().map { it.name }
                BookExportData(book, bookAnnotations, collections)
            }
        }
    }

    fun exportSingle(data: BookExportData, format: ExportFormat): SingleExportResult {
        val filename = NotesExportFormatter.defaultSingleFilename(data.book.title, format)
        val content = when (format) {
            ExportFormat.OBSIDIAN_MARKDOWN -> NotesExportFormatter.formatSingleBookMarkdown(data)
            ExportFormat.READWISE_CSV -> NotesExportFormatter.formatSingleBookReadwiseCsv(data)
            ExportFormat.ANKI_TSV -> NotesExportFormatter.formatSingleBookAnkiTsv(data)
            ExportFormat.STRUCTURED_JSON -> NotesExportFormatter.formatSingleBookJson(data)
            ExportFormat.PLAIN_TEXT -> NotesExportFormatter.formatSingleBookPlainText(data)
            ExportFormat.VAULT_ZIP -> NotesExportFormatter.formatSingleBookMarkdown(data)
        }
        return SingleExportResult(
            format = format,
            filename = filename,
            content = content,
            mimeType = format.mimeType,
            highlightCount = data.annotations.size
        )
    }

    fun exportBatch(booksData: List<BookExportData>, format: ExportFormat): BatchExportResult {
        val filename = NotesExportFormatter.defaultBatchFilename(format)
        val totalHighlights = booksData.sumOf { it.annotations.size }

        return when (format) {
            ExportFormat.VAULT_ZIP -> {
                val zipBytes = NotesExportFormatter.buildVaultZip(booksData)
                BatchExportResult(
                    format = format,
                    filename = filename,
                    bookCount = booksData.size,
                    highlightCount = totalHighlights,
                    binaryPayload = zipBytes,
                    mimeType = format.mimeType
                )
            }
            ExportFormat.READWISE_CSV -> {
                val csv = NotesExportFormatter.formatBatchReadwiseCsv(booksData)
                BatchExportResult(
                    format = format,
                    filename = filename,
                    bookCount = booksData.size,
                    highlightCount = totalHighlights,
                    textPayload = csv,
                    mimeType = format.mimeType
                )
            }
            ExportFormat.ANKI_TSV -> {
                val tsv = NotesExportFormatter.formatBatchAnkiTsv(booksData)
                BatchExportResult(
                    format = format,
                    filename = filename,
                    bookCount = booksData.size,
                    highlightCount = totalHighlights,
                    textPayload = tsv,
                    mimeType = format.mimeType
                )
            }
            ExportFormat.STRUCTURED_JSON -> {
                val json = NotesExportFormatter.formatBatchJson(booksData)
                BatchExportResult(
                    format = format,
                    filename = filename,
                    bookCount = booksData.size,
                    highlightCount = totalHighlights,
                    textPayload = json,
                    mimeType = format.mimeType
                )
            }
            ExportFormat.OBSIDIAN_MARKDOWN -> {
                val md = NotesExportFormatter.formatBatchCombinedMarkdown(booksData)
                BatchExportResult(
                    format = format,
                    filename = filename,
                    bookCount = booksData.size,
                    highlightCount = totalHighlights,
                    textPayload = md,
                    mimeType = format.mimeType
                )
            }
            ExportFormat.PLAIN_TEXT -> {
                val text = booksData.joinToString("\n\n========================================\n\n") {
                    NotesExportFormatter.formatSingleBookPlainText(it)
                }
                BatchExportResult(
                    format = format,
                    filename = filename,
                    bookCount = booksData.size,
                    highlightCount = totalHighlights,
                    textPayload = text,
                    mimeType = format.mimeType
                )
            }
        }
    }

    suspend fun writeSingleToStream(result: SingleExportResult, outputStream: OutputStream) = withContext(Dispatchers.IO) {
        outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(result.content)
            writer.flush()
        }
    }

    suspend fun writeBatchToStream(result: BatchExportResult, outputStream: OutputStream) = withContext(Dispatchers.IO) {
        if (result.binaryPayload != null) {
            outputStream.use { out ->
                out.write(result.binaryPayload)
                out.flush()
            }
        } else if (result.textPayload != null) {
            outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(result.textPayload)
                writer.flush()
            }
        }
    }

    fun shareSingle(context: Context, result: SingleExportResult) {
        shareText(context, result.filename, result.mimeType, result.content, context.getString(R.string.library_top_export_notes))
    }

    fun shareBatch(context: Context, result: BatchExportResult) {
        val title = context.getString(R.string.notes_export_export_library_notes)
        if (result.textPayload != null) {
            shareText(context, result.filename, result.mimeType, result.textPayload, title)
        } else if (result.binaryPayload != null) {
            shareFile(context, result.filename, result.mimeType, result.binaryPayload, title)
        }
    }

    private fun shareText(context: Context, filename: String, mimeType: String, text: String, title: String) {
        if (!fitsInShareIntent(text)) {
            shareFile(context, filename, mimeType, text.toByteArray(Charsets.UTF_8), title)
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, filename)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startChooser(context, intent, title)
    }

    private fun shareFile(context: Context, filename: String, mimeType: String, bytes: ByteArray, title: String) {
        try {
            val cacheDir = File(context.cacheDir, "exports")
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val tempFile = File(cacheDir, filename)
            tempFile.writeBytes(bytes)

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_SUBJECT, filename)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startChooser(context, intent, title)
        } catch (e: Exception) {
            Log.w(TAG, "Could not share the export", e)
            Toast.makeText(context, context.getString(R.string.notes_export_share_failed), Toast.LENGTH_LONG).show()
        }
    }

    private fun startChooser(context: Context, intent: Intent, title: String) {
        val chooser = Intent.createChooser(intent, title)
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun copyToClipboard(context: Context, text: String, label: String = "Notes") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard?.setPrimaryClip(clip)
    }

    companion object {
        private const val TAG = "NotesExporter"

        /** Android refuses intents near 1 MB in total, and text takes two bytes a letter. */
        private const val MAX_SHARED_TEXT_LENGTH = 100_000

        /** Whether [text] can travel inside a share intent; longer text is shared as a file. */
        internal fun fitsInShareIntent(text: String): Boolean = text.length <= MAX_SHARED_TEXT_LENGTH
    }
}
