package com.jdluu.leafline.library.rescan

import com.jdluu.leafline.runCatchingUnlessCancelled

class FolderRescanCoordinator(
    private val engine: RescanEngine,
    private val scanFolder: suspend (folderUri: String, occupied: MutableMap<String, String>) -> FolderScan
) {

    suspend fun rescanOne(
        folderUri: String,
        occupied: MutableMap<String, String> = mutableMapOf()
    ): FolderRescanResult = rescanSingle(folderUri, occupied)

    suspend fun rescanAll(
        folderUris: List<String>,
        occupied: MutableMap<String, String> = mutableMapOf()
    ): RescanSummary {
        val results = folderUris.map { rescanSingle(it, occupied) }
        val totals = RescanCounts(
            added = results.sumOf { (it as? FolderRescanResult.Success)?.counts?.added ?: 0 },
            updated = results.sumOf { (it as? FolderRescanResult.Success)?.counts?.updated ?: 0 },
            skipped = results.sumOf { (it as? FolderRescanResult.Success)?.counts?.skipped ?: 0 },
            failedFiles = results.sumOf { (it as? FolderRescanResult.Success)?.counts?.failedFiles ?: 0 },
            failures = results.flatMap { (it as? FolderRescanResult.Success)?.counts?.failures.orEmpty() }
        )
        return RescanSummary(folderResults = results, totals = totals)
    }

    private suspend fun rescanSingle(
        folderUri: String,
        occupied: MutableMap<String, String>
    ): FolderRescanResult {
        val scan = runCatchingUnlessCancelled { scanFolder(folderUri, occupied) }.getOrElse {
            return FolderRescanResult.Failed(
                folderUri = folderUri,
                reason = it.message.orEmpty(),
                recoverable = true
            )
        }
        return when (scan) {
            FolderScan.NoPermission -> FolderRescanResult.Failed(
                folderUri = folderUri,
                reason = "Folder permission missing or revoked",
                recoverable = true
            )
            FolderScan.Missing -> FolderRescanResult.Failed(
                folderUri = folderUri,
                reason = "Folder no longer exists",
                recoverable = true
            )
            is FolderScan.Scanned -> FolderRescanResult.Success(engine.reconcile(scan.files))
        }
    }
}
