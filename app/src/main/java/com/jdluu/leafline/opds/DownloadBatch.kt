package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.DownloadStatus

data class DownloadBatch(
    val finished: Int,
    val failed: Int,
    val remaining: Int,
    val currentTitle: String?
) {
    val total: Int
        get() = finished + remaining

    companion object {
        fun of(downloads: List<QueuedDownload>) = DownloadBatch(
            finished = downloads.count { it.status is DownloadStatus.Success },
            failed = downloads.count { it.status is DownloadStatus.Error },
            remaining = downloads.count { it.status.isActive },
            currentTitle = downloads.firstOrNull { it.status.isActive && it.status !== DownloadStatus.Waiting }?.title
        )
    }
}
