package com.jdluu.leafline.library

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LibraryFolderViewModel(
    private val store: LibraryFolderStore,
    private val metadata: FolderMetadata
) : ViewModel() {

    private val _folders = MutableStateFlow(store.load().map { toFolder(it) })
    val folders: StateFlow<List<LibraryFolder>> = _folders.asStateFlow()

    fun refresh() {
        _folders.value = store.load().map { toFolder(it) }
    }

    fun remove(uri: String) {
        val folder = _folders.value.firstOrNull { it.uri == uri }
        if (folder == null) return
        runCatching { metadata.releasePersistedReadGrant(uri) }
        store.remove(uri)
        refresh()
    }

    private fun toFolder(uri: String): LibraryFolder = LibraryFolder(
        uri = uri,
        label = runCatching { metadata.labelFor(uri) }.getOrNull(),
        accessible = runCatching { metadata.hasPersistedReadGrant(uri) && metadata.exists(uri) }
            .getOrDefault(false)
    )
}
