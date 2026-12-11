package com.jdluu.leafline.library

import com.jdluu.leafline.knownStorageFailure
import com.jdluu.leafline.DrmProtectedEpubException
import com.jdluu.leafline.EpubImporter
import com.jdluu.leafline.FileHashUtil
import com.jdluu.leafline.library.rescan.RescanTargetFile
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException

sealed interface SafStageResult {
    data class Imported(val book: LibraryBook) : SafStageResult
    /** Why [fileName] was not added; [detail] is the system's own message, when there is one. */
    data class Failed(
        val fileName: String,
        val reason: StageFailure,
        val detail: String? = null
    ) : SafStageResult
}

/** Why a picked file could not join the library. The library screen puts it into words. */
enum class StageFailure { COPY_FAILED, CANNOT_OPEN, EMPTY, NOT_EPUB, DRM_PROTECTED, SAVE_FAILED, IMPORT_FAILED }

/**
 * Stages a SAF-selected EPUB stream into a temporary file, hashes and parses it,
 * deduplicates against already-installed files holding the same bytes, and moves
 * new content to a collision-free path under [filesDir].
 */
object SafEpubStager {

    /** Names a picker copy until it is installed; [StagingFileSweep] removes abandoned ones. */
    const val STAGING_PREFIX = "saf-import-"
    const val STAGING_SUFFIX = ".epub"

    suspend fun stageAndImport(
        filesDir: File,
        displayName: String,
        openStream: () -> InputStream?,
        importer: EpubImporter,
        occupied: MutableMap<String, String>
    ): SafStageResult {
        val staged = try {
            File.createTempFile(STAGING_PREFIX, STAGING_SUFFIX, filesDir)
        } catch (e: Exception) {
            return SafStageResult.Failed(displayName, StageFailure.COPY_FAILED, knownStorageFailure(e))
        }

        return try {
            val stream = openStream() ?: run {
                staged.delete()
                return SafStageResult.Failed(displayName, StageFailure.CANNOT_OPEN)
            }

            stream.use { input ->
                staged.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            if (staged.length() == 0L) {
                staged.delete()
                return SafStageResult.Failed(displayName, StageFailure.EMPTY)
            }

            val fileHash = FileHashUtil.computeSha256(staged)
            val imported = importer.importEpub(staged, fileHash)
                ?.let { BookMetadataMapper.withFileNameTitle(it, displayName) }
                ?: run {
                    staged.delete()
                    return SafStageResult.Failed(displayName, StageFailure.NOT_EPUB)
                }

            // Same bytes already on disk in the library: reuse that path and drop the stage.
            val existingDuplicatePath = occupied.entries
                .firstOrNull { (path, hash) -> hash == fileHash && File(path).isFile }
                ?.key
            if (existingDuplicatePath != null) {
                staged.delete()
                return SafStageResult.Imported(imported.copy(filePath = existingDuplicatePath))
            }

            val target = RescanTargetFile.resolve(
                filesDir = filesDir,
                displayName = displayName,
                contentHash = fileHash,
                occupied = occupied
            )

            val installed = installAtTarget(staged, target, fileHash, occupied)
            if (!installed) {
                SafStageResult.Failed(displayName, StageFailure.SAVE_FAILED)
            } else {
                SafStageResult.Imported(imported.copy(filePath = target.absolutePath))
            }
        } catch (e: CancellationException) {
            staged.delete()
            throw e
        } catch (_: DrmProtectedEpubException) {
            staged.delete()
            SafStageResult.Failed(displayName, StageFailure.DRM_PROTECTED)
        } catch (e: Exception) {
            staged.delete()
            SafStageResult.Failed(displayName, StageFailure.IMPORT_FAILED, knownStorageFailure(e))
        }
    }

    private fun installAtTarget(
        staged: File,
        target: File,
        contentHash: String,
        occupied: MutableMap<String, String>
    ): Boolean {
        val holder = occupied[target.absolutePath]
        if (holder != null && holder != contentHash) {
            staged.delete()
            return false
        }

        if (target.exists() && holder == contentHash) {
            staged.delete()
            occupied[target.absolutePath] = contentHash
            return true
        }

        if (staged.renameTo(target)) {
            occupied[target.absolutePath] = contentHash
            return true
        }

        staged.delete()
        return false
    }
}
