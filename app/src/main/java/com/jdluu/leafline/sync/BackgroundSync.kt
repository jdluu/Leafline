package com.jdluu.leafline.sync

import com.jdluu.leafline.hardcover.HardcoverConfig

/** KOReader and Hardcover share one background job, so it stops only when both are off. */
fun isBackgroundSyncNeeded(koreader: KoreaderSyncConfig?, hardcover: HardcoverConfig?): Boolean =
    koreader?.enabled == true || hardcover?.enabled == true
