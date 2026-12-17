package com.jdluu.leafline.library.rescan

interface FolderRescanRunner {
    suspend fun rescanOne(folderUri: String): FolderRescanResult

    suspend fun rescanAll(folderUris: List<String>): RescanSummary
}
