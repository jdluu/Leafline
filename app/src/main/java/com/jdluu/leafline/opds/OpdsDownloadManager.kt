package com.jdluu.leafline.opds

import android.content.Context
import com.jdluu.leafline.DrmProtectedEpubException
import com.jdluu.leafline.EpubImporter
import com.jdluu.leafline.FileHashUtil
import com.jdluu.leafline.library.BookMetadataMapper
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.LibraryImportReconciler
import com.jdluu.leafline.opds.model.DownloadFailure
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Manages downloading EPUBs from OPDS catalogs, parsing metadata, and inserting into the library.
 */
class OpdsDownloadManager(
    private val context: Context,
    private val opdsClient: OpdsClient,
    private val importer: EpubImporter,
    private val importReconciler: LibraryImportReconciler,
    private val scope: CoroutineScope
) {

    private val _downloadStatuses = MutableStateFlow<Map<String, DownloadStatus>>(emptyMap())
    val downloadStatuses: StateFlow<Map<String, DownloadStatus>> = _downloadStatuses.asStateFlow()

    fun downloadAndImport(
        book: OpdsBook,
        authHeader: String? = null,
        onSuccess: (LibraryBook) -> Unit = {},
        onError: (DownloadStatus.Error) -> Unit = {}
    ) {
        val downloadUrl = book.downloadUrl
        if (downloadUrl.isNullOrBlank()) {
            val error = DownloadStatus.Error(DownloadFailure.NO_LINK)
            _downloadStatuses.value = _downloadStatuses.value + (book.id to error)
            onError(error)
            return
        }

        scope.launch {
            _downloadStatuses.value = _downloadStatuses.value + (book.id to DownloadStatus.Downloading(0f))

            val sanitizedTitle = book.title
                .replace(Regex("[^a-zA-Z0-9.-]"), "_")
                .take(30)
                .ifBlank { "book" }
            val fileName = "${sanitizedTitle}_${System.currentTimeMillis()}.epub"
            val targetFile = File(context.filesDir, fileName)

            val downloadResult = opdsClient.downloadEpubFile(downloadUrl, targetFile, authHeader) { fraction ->
                _downloadStatuses.value = _downloadStatuses.value + (book.id to DownloadStatus.Downloading(fraction))
            }

            downloadResult.fold(
                onSuccess = { file ->
                    _downloadStatuses.value = _downloadStatuses.value + (book.id to DownloadStatus.Importing)
                    var drmProtected = false
                    val importResult = withContext(Dispatchers.IO) {
                        try {
                            val hash = FileHashUtil.computeSha256(file)
                            // The catalog names the book even when the file does not.
                            val libraryBook = importer.importEpub(file, hash)
                                ?.let { BookMetadataMapper.withFileNameTitle(it, book.title) }
                            if (libraryBook != null) {
                                // Same path as a picker import: a re-download keeps the
                                // book's position, status, rating, and tags.
                                importReconciler.addOrReconcile(libraryBook)
                            } else {
                                file.delete()
                                null
                            }
                        } catch (e: DrmProtectedEpubException) {
                            drmProtected = true
                            file.delete()
                            null
                        } catch (e: Exception) {
                            file.delete()
                            null
                        }
                    }

                    if (importResult != null) {
                        _downloadStatuses.value = _downloadStatuses.value + (book.id to DownloadStatus.Success(importResult))
                        onSuccess(importResult)
                    } else {
                        val error = DownloadStatus.Error(
                            if (drmProtected) DownloadFailure.DRM_PROTECTED else DownloadFailure.NOT_EPUB
                        )
                        _downloadStatuses.value = _downloadStatuses.value + (book.id to error)
                        onError(error)
                    }
                },
                onFailure = { error ->
                    val failure = DownloadStatus.Error(DownloadFailure.FAILED, opdsFailureMessage(error))
                    _downloadStatuses.value = _downloadStatuses.value + (book.id to failure)
                    onError(failure)
                }
            )
        }
    }
}
