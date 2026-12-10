package com.jdluu.leafline.library.rescan

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.jdluu.leafline.EpubImporter
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LocalEpubDocumentScanner
import com.jdluu.leafline.library.SafEpubStager
import com.jdluu.leafline.library.SafStageResult
import com.jdluu.leafline.library.data.LibraryRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * SAF-backed [FolderRescanRunner].
 *
 * Enumerates a saved SAF tree with [LocalEpubDocumentScanner] and stages each
 * discovered document through [SafEpubStager], the same path an import takes:
 * a unique temp file, parsed via [EpubImporter], then placed at a collision-free
 * app-private path via [RescanTargetFile].
 *
 * Content is staged before any final path is chosen so a document whose bytes
 * changed never overwrites a file an existing library record references: the
 * old file is preserved until the new content is represented consistently at
 * its own unique path.
 *
 * A folder whose persisted read grant is missing is reported as
 * [FolderScan.NoPermission]; a document that cannot be copied or parsed is
 * reported as [ScannedFile.Failed] and never aborts the batch.
 */
class SaFFolderRescanRunner(
    private val contentResolver: ContentResolver,
    private val context: Context,
    private val importer: EpubImporter,
    private val repository: LibraryRepository,
    private val deleteOrphanedFile: (path: String) -> Unit
) : FolderRescanRunner {

    private val rescanMutex = Mutex()

    private val coordinator = FolderRescanCoordinator(
        engine = RescanEngine(
            loadExisting = repository::getBookByFileHash,
            persistAdded = { book -> repository.addBook(book) },
            persistUpdated = { book -> repository.updateBook(book) },
            lookupByStableId = repository::getBookByStableId,
            lookupByPublication = { publication ->
                repository.getAllBooks().first().firstOrNull { book ->
                    BookIdentity.publicationOf(book.stableId) == publication
                }
            },
            fileExists = { path -> File(path).isFile },
            releaseFile = { path ->
                if (repository.getBookByFilePath(path) == null) deleteOrphanedFile(path)
            }
        ),
        scanFolder = ::scanFolder
    )

    override suspend fun rescanOne(folderUri: String): FolderRescanResult = rescanMutex.withLock {
        coordinator.rescanOne(folderUri, seedOccupiedPaths())
    }

    override suspend fun rescanAll(folderUris: List<String>): RescanSummary = rescanMutex.withLock {
        coordinator.rescanAll(folderUris, seedOccupiedPaths())
    }

    private suspend fun seedOccupiedPaths(): MutableMap<String, String> =
        repository.getAllBooks()
            .first()
            .associate { it.filePath to it.fileHash }
            .toMutableMap()

    private suspend fun scanFolder(
        folderUri: String,
        occupied: MutableMap<String, String>
    ): FolderScan {
        val treeUri = Uri.parse(folderUri)
        if (!hasReadGrant(treeUri)) return FolderScan.NoPermission
        if (!LocalEpubDocumentScanner.rootExists(contentResolver, treeUri)) return FolderScan.Missing
        val files = LocalEpubDocumentScanner.scanTree(contentResolver, treeUri)
            .map { importDocument(it, occupied) }
        return FolderScan.Scanned(files)
    }

    private fun hasReadGrant(treeUri: Uri): Boolean =
        contentResolver.persistedUriPermissions.any { it.uri == treeUri && it.isReadPermission }

    private suspend fun importDocument(
        documentUri: Uri,
        occupied: MutableMap<String, String>
    ): ScannedFile {
        val displayName = try {
            displayName(documentUri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            documentUri.lastPathSegment ?: "book"
        }
        // The same staging an import uses, so a rescan refuses a DRM-locked or non-EPUB file
        // for the same reason, in the same words, and never touches a path a book still uses.
        return when (
            val result = SafEpubStager.stageAndImport(
                filesDir = context.filesDir,
                displayName = displayName,
                openStream = { contentResolver.openInputStream(documentUri) },
                importer = importer,
                occupied = occupied
            )
        ) {
            is SafStageResult.Imported -> ScannedFile.Imported(result.book)
            is SafStageResult.Failed -> ScannedFile.Failed(result)
        }
    }

    private fun displayName(documentUri: Uri): String {
        var name: String? = null
        contentResolver.query(documentUri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex >= 0) name = cursor.getString(nameIndex)
        }
        return name ?: documentUri.lastPathSegment ?: "book"
    }
}
