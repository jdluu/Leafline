package com.jdluu.leafline.opds

import android.content.Context
import android.graphics.Bitmap
import com.jdluu.leafline.DrmProtectedEpubException
import com.jdluu.leafline.EpubImporter
import com.jdluu.leafline.FileHashUtil
import com.jdluu.leafline.knownStorageFailure
import com.jdluu.leafline.library.BookMetadataMapper
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.LibraryImportReconciler
import com.jdluu.leafline.library.cover.CoverCache
import com.jdluu.leafline.library.cover.PublicationCoverWriter
import com.jdluu.leafline.opds.model.DownloadFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class BookDownload(
    val url: String,
    val title: String,
    val coverUrl: String?,
    val queuedAt: Long
)

sealed interface DownloadOutcome {
    data class Added(val book: LibraryBook) : DownloadOutcome
    data class Failed(val reason: DownloadFailure, val message: String? = null) : DownloadOutcome
    data class Interrupted(val message: String?) : DownloadOutcome
}

class OpdsBookDownloader(
    private val context: Context,
    private val opdsClient: OpdsClient,
    private val importer: EpubImporter,
    private val importReconciler: LibraryImportReconciler,
    private val catalogCover: suspend (url: String, authHeader: String?) -> Bitmap? = { url, auth ->
        OpdsCoverLoader.loadCover(url, context.cacheDir, auth)
    },
    private val coverCache: Lazy<CoverCache> = lazy { CoverCache(CoverCache.coversDirectory(context.filesDir)) },
    private val freeBytes: () -> Long = { context.filesDir.usableSpace }
) {

    private val partialsDir = File(context.filesDir, PARTIALS_DIRECTORY)

    suspend fun download(
        request: BookDownload,
        authHeader: String? = null,
        coverAuthHeader: String? = null,
        onProgress: (Float) -> Unit = {},
        onImporting: () -> Unit = {},
        onAdded: suspend (LibraryBook) -> Unit = {}
    ): DownloadOutcome {
        if (freeBytes() < MIN_FREE_BYTES) {
            return DownloadOutcome.Failed(DownloadFailure.FAILED, knownStorageFailure(IOException("ENOSPC")))
        }
        val result = opdsClient.downloadEpubFile(
            downloadUrl = request.url,
            destinationFile = File(context.filesDir, fileNameOf(request)),
            authHeader = authHeader,
            partialFile = partialFileOf(request.url),
            onProgress = onProgress
        )
        return result.fold(
            onSuccess = { file ->
                onImporting()
                withContext(NonCancellable + Dispatchers.IO) {
                    addToLibrary(file, request, coverAuthHeader).also { outcome ->
                        if (outcome is DownloadOutcome.Added) onAdded(outcome.book)
                    }
                }
            },
            onFailure = { error ->
                val message = opdsFailureMessage(error)
                if (isWorthRetrying(error)) {
                    DownloadOutcome.Interrupted(message)
                } else {
                    DownloadOutcome.Failed(DownloadFailure.FAILED, message)
                }
            }
        )
    }

    suspend fun discardPartial(url: String) = withContext(Dispatchers.IO) { deletePartial(partialFileOf(url)) }

    suspend fun discardPartialsExcept(urls: Collection<String>) = withContext(Dispatchers.IO) {
        val kept = urls.flatMapTo(HashSet()) { url ->
            partialFileOf(url).let { listOf(it.name, validatorFileOf(it).name) }
        }
        partialsDir.listFiles().orEmpty().filter { it.name !in kept }.forEach { it.delete() }
    }

    private suspend fun addToLibrary(file: File, request: BookDownload, coverAuthHeader: String?): DownloadOutcome =
        try {
            val hash = FileHashUtil.computeSha256(file)
            val book = importer.importEpub(file, hash)
                ?.let { BookMetadataMapper.withFileNameTitle(it, request.title) }
                ?.let { withCatalogCover(it, request.coverUrl, coverAuthHeader) }
            if (book != null) {
                DownloadOutcome.Added(importReconciler.addOrReconcile(book))
            } else {
                file.delete()
                DownloadOutcome.Failed(DownloadFailure.NOT_EPUB)
            }
        } catch (_: DrmProtectedEpubException) {
            file.delete()
            DownloadOutcome.Failed(DownloadFailure.DRM_PROTECTED)
        } catch (_: Exception) {
            file.delete()
            DownloadOutcome.Failed(DownloadFailure.NOT_EPUB)
        }

    private suspend fun withCatalogCover(imported: LibraryBook, coverUrl: String?, coverAuthHeader: String?): LibraryBook {
        if (imported.coverPath != null) return imported
        val url = coverUrl?.takeIf { it.isNotBlank() } ?: return imported
        val path = try {
            catalogCover(url, coverAuthHeader)?.let { PublicationCoverWriter.storeBitmap(it, imported.stableId, coverCache.value) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return if (path != null) imported.copy(coverPath = path) else imported
    }

    private fun partialFileOf(url: String) = File(partialsDir, "${urlKey(url)}.part")

    private fun fileNameOf(request: BookDownload): String {
        val title = request.title.replace(Regex("[^a-zA-Z0-9.-]"), "_").take(30).ifBlank { "book" }
        return "${title}_${request.queuedAt}_${urlKey(request.url).take(8)}.epub"
    }

    private fun urlKey(url: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }.take(40)

    companion object {
        internal const val PARTIALS_DIRECTORY = "catalog-downloads"
        private const val MIN_FREE_BYTES = 50L * 1024 * 1024

        internal fun isWorthRetrying(error: Throwable): Boolean = when (error) {
            is OpdsHttpException -> error.code in RETRYABLE_CODES || error.code >= 500
            is IOException -> knownStorageFailure(error) == null
            else -> false
        }

        private val RETRYABLE_CODES = setOf(408, 425, 429)
    }
}
