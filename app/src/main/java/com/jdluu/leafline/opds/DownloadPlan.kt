package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.OpdsBook

data class DownloadPlan(
    val count: Int,
    val knownBytes: Long,
    val unsizedCount: Int,
    val freeBytes: Long,
    val onMeteredNetwork: Boolean,
    val wifiOnly: Boolean
) {
    val fits: Boolean
        get() = knownBytes + SPARE_BYTES <= freeBytes

    val needsConfirmation: Boolean
        get() = count >= CONFIRM_FROM || knownBytes >= CONFIRM_FROM_BYTES || !fits || (onMeteredNetwork && !wifiOnly)

    companion object {
        internal const val CONFIRM_FROM = 20
        internal const val CONFIRM_FROM_BYTES = 500L * 1024 * 1024
        internal const val SPARE_BYTES = 50L * 1024 * 1024

        fun of(books: Collection<OpdsBook>, freeBytes: Long, onMeteredNetwork: Boolean, wifiOnly: Boolean) = DownloadPlan(
            count = books.size,
            knownBytes = books.sumOf { it.sizeBytes ?: 0L },
            unsizedCount = books.count { it.sizeBytes == null },
            freeBytes = freeBytes,
            onMeteredNetwork = onMeteredNetwork,
            wifiOnly = wifiOnly
        )
    }
}
