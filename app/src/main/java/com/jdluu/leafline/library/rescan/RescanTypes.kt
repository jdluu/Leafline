package com.jdluu.leafline.library.rescan

import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.SafStageResult

sealed interface ScannedFile {
    data class Imported(val book: LibraryBook) : ScannedFile

    data class Failed(val failure: SafStageResult.Failed) : ScannedFile
}

sealed interface FolderScan {
    data class Scanned(val files: List<ScannedFile>) : FolderScan

    data object NoPermission : FolderScan

    data object Missing : FolderScan
}

data class RescanCounts(
    val added: Int = 0,
    val updated: Int = 0,
    val skipped: Int = 0,
    val failedFiles: Int = 0,
    val failures: List<SafStageResult.Failed> = emptyList()
) {
    val total: Int get() = added + updated + skipped + failedFiles
}

sealed interface FolderRescanResult {
    data class Success(val counts: RescanCounts) : FolderRescanResult

    data class Failed(
        val folderUri: String,
        val reason: String = "",
        val recoverable: Boolean
    ) : FolderRescanResult
}

data class RescanSummary(
    val folderResults: List<FolderRescanResult>,
    val totals: RescanCounts
)

internal sealed interface MergeOutcome {
    data class Added(val book: LibraryBook) : MergeOutcome
    data class Updated(val book: LibraryBook) : MergeOutcome

    data class Replaced(val book: LibraryBook, val previousPath: String) : MergeOutcome

    data class OtherEdition(val unusedPath: String) : MergeOutcome
    data object Skipped : MergeOutcome
}
