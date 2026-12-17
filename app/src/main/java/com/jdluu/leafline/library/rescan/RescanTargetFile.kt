package com.jdluu.leafline.library.rescan

import com.jdluu.leafline.sanitizeFileName
import java.io.File

object RescanTargetFile {
    fun resolve(
        filesDir: File,
        displayName: String,
        contentHash: String,
        occupied: Map<String, String>
    ): File {
        val base = sanitizeFileName(displayName)
        val stem = stripEpubExtension(base)

        val preferred = File(filesDir, base)
        val preferredHolder = occupied[preferred.absolutePath]
        if ((preferredHolder == null && !preferred.exists()) || preferredHolder == contentHash) {
            return preferred
        }

        for (i in 2..Int.MAX_VALUE) {
            val alt = File(filesDir, "$stem-$i.epub")
            val holderHash = occupied[alt.absolutePath]
            if ((holderHash == null && !alt.exists()) || holderHash == contentHash) return alt
        }
        error("unable to allocate a target path for $base")
    }

    private fun stripEpubExtension(name: String): String {
        val lower = name.lowercase()
        return if (lower.endsWith(".epub")) name.dropLast(5) else name
    }
}
