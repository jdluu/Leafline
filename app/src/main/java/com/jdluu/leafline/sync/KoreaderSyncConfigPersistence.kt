package com.jdluu.leafline.sync

interface KoreaderSyncConfigPersistence {

    fun load(): KoreaderSyncConfig?

    fun save(config: KoreaderSyncConfig)

    fun clear()
}
