package com.jdluu.leafline.sync

import java.net.URI

internal fun koreaderSyncSummary(config: KoreaderSyncConfig?): KoreaderSyncSummary {
    if (config == null || config.serverUrl.isBlank()) return KoreaderSyncSummary.NotSetUp
    val url = config.serverUrl.trim()
    val host = runCatching { URI(url) }.getOrNull()?.host
    val where = (host ?: url).removePrefix("www.")
    return if (config.enabled) KoreaderSyncSummary.On(where) else KoreaderSyncSummary.Off(where)
}

internal sealed interface KoreaderSyncSummary {
    data object NotSetUp : KoreaderSyncSummary
    data class On(val server: String) : KoreaderSyncSummary
    data class Off(val server: String) : KoreaderSyncSummary
}

internal fun isKoreaderServerUrlValid(raw: String): Boolean {
    val url = raw.trim()
    if (url.isEmpty()) return false
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
}

internal fun koreaderConfigToSave(
    form: KoreaderSyncConfig,
    stored: KoreaderSyncConfig?
): KoreaderSyncConfig {
    val firstServer = stored == null || stored.serverUrl.isBlank()
    return if (firstServer) form.copy(enabled = true) else form
}
