package com.jdluu.leafline.sync

import com.jdluu.leafline.hardcover.HardcoverConfig

fun isBackgroundSyncNeeded(koreader: KoreaderSyncConfig?, hardcover: HardcoverConfig?): Boolean =
    koreader?.enabled == true || hardcover?.enabled == true
