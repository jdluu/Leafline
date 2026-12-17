package com.jdluu.leafline.library

import com.jdluu.leafline.opds.DOWNLOADING_SUFFIX
import java.io.File

object StagingFileSweep {

    const val DEFAULT_MAX_AGE_MILLIS = 60 * 60 * 1000L

    fun sweep(filesDir: File, nowMillis: Long, maxAgeMillis: Long = DEFAULT_MAX_AGE_MILLIS): Int {
        val candidates = filesDir.listFiles() ?: return 0
        var deleted = 0
        for (file in candidates) {
            if (!file.isFile || !isStagingName(file.name)) continue
            if (nowMillis - file.lastModified() < maxAgeMillis) continue
            if (file.delete()) deleted++
        }
        return deleted
    }

    internal fun isStagingName(name: String): Boolean =
        (name.startsWith(SafEpubStager.STAGING_PREFIX) && name.endsWith(SafEpubStager.STAGING_SUFFIX)) ||
            name.endsWith(DOWNLOADING_SUFFIX)
}
