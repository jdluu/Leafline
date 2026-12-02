package com.jdluu.leafline.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ImportProgress(
    val label: String,
    val processed: Int = 0,
    val total: Int? = null
)

/**
 * Imports picked files and folders in a scope that outlives the screen, so rotating or
 * leaving the app cannot stop an import halfway. Each book joins the library as soon as
 * its file is copied; an import the system kills keeps everything finished before that.
 *
 * Documents and folders are content URIs in string form, which keeps this free of Android.
 */
class LibraryImportRunner(
    private val scope: CoroutineScope,
    private val seedOccupied: suspend () -> MutableMap<String, String>,
    private val scanFolder: suspend (folderUri: String) -> List<String>,
    private val stage: suspend (documentUri: String, occupied: MutableMap<String, String>) -> SafStageResult,
    private val addToLibrary: suspend (LibraryBook) -> Unit
) {
    private val mutex = Mutex()

    private val _progress = MutableStateFlow<ImportProgress?>(null)
    val progress: StateFlow<ImportProgress?> = _progress.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)

    /** One summary per import, held until a screen is there to show it. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun importFiles(documentUris: List<String>) = run("Importing books…") { documentUris }

    fun importFolder(folderUri: String) = run("Importing folder…") {
        _progress.value = ImportProgress("Scanning folder…")
        scanFolder(folderUri)
    }

    private fun run(label: String, documents: suspend () -> List<String>) {
        scope.launch {
            mutex.withLock {
                try {
                    _messages.trySend(importAll(label, documents()))
                } catch (e: Exception) {
                    _messages.trySend("Import failed: ${e.message ?: "unknown error"}")
                } finally {
                    _progress.value = null
                }
            }
        }
    }

    private suspend fun importAll(label: String, documents: List<String>): String {
        val occupied = seedOccupied()
        var imported = 0
        val errors = mutableListOf<String>()
        _progress.value = ImportProgress(label, 0, documents.size.takeIf { it > 0 })
        documents.forEachIndexed { index, document ->
            when (val result = stage(document, occupied)) {
                is SafStageResult.Imported -> {
                    addToLibrary(result.book)
                    imported++
                }
                is SafStageResult.Failed -> errors += result.message
            }
            _progress.value = ImportProgress(label, index + 1, documents.size)
        }
        return when {
            documents.isEmpty() -> "No EPUB files found"
            errors.isEmpty() -> "Imported $imported book(s)"
            imported > 0 -> "Imported $imported book(s), ${errors.size} failed"
            errors.size == 1 -> errors.single()
            else -> "Failed to import ${errors.size} EPUB(s)"
        }
    }
}
