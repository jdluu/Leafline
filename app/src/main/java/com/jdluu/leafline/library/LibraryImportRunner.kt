package com.jdluu.leafline.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ImportProgress(
    val label: String,
    val processed: Int = 0,
    val total: Int? = null
)

data class ImportReport(val summary: String, val failures: List<SafStageResult.Failed>)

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
    /** Returns false when the library already had this exact file. */
    private val addToLibrary: suspend (LibraryBook) -> Boolean
) {
    private val mutex = Mutex()

    private val _progress = MutableStateFlow<ImportProgress?>(null)
    val progress: StateFlow<ImportProgress?> = _progress.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)

    /** The result of an import with nothing to explain, held until a screen shows it. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val _problems = MutableStateFlow<List<ImportReport>>(emptyList())

    /** Imports where files failed, oldest first, kept until the reader dismisses them. */
    val problems: StateFlow<List<ImportReport>> = _problems.asStateFlow()

    fun dismissProblem() = _problems.update { it.drop(1) }

    fun importFiles(documentUris: List<String>) = run("Importing books…") { documentUris }

    fun importFolder(folderUri: String) = run("Importing folder…") {
        _progress.value = ImportProgress("Scanning folder…")
        scanFolder(folderUri)
    }

    private fun run(label: String, documents: suspend () -> List<String>) {
        scope.launch {
            mutex.withLock {
                try {
                    val report = importAll(label, documents())
                    if (report.failures.isEmpty()) {
                        _messages.trySend(report.summary)
                    } else {
                        _problems.update { it + report }
                    }
                } catch (e: Exception) {
                    _messages.trySend("Import failed: ${e.message ?: "unknown error"}")
                } finally {
                    _progress.value = null
                }
            }
        }
    }

    private suspend fun importAll(label: String, documents: List<String>): ImportReport {
        val occupied = seedOccupied()
        var added = 0
        var alreadyThere = 0
        val failures = mutableListOf<SafStageResult.Failed>()
        _progress.value = ImportProgress(label, 0, documents.size.takeIf { it > 0 })
        documents.forEachIndexed { index, document ->
            when (val result = stage(document, occupied)) {
                is SafStageResult.Imported -> if (addToLibrary(result.book)) added++ else alreadyThere++
                is SafStageResult.Failed -> failures += result
            }
            _progress.value = ImportProgress(label, index + 1, documents.size)
        }
        return ImportReport(summary(added, alreadyThere, failures.size), failures)
    }

    private fun summary(added: Int, alreadyThere: Int, failed: Int): String = listOfNotNull(
        "${count(added, "book")} imported".takeIf { added > 0 },
        "${count(alreadyThere, "book")} already in your library".takeIf { alreadyThere > 0 },
        "${count(failed, "file")} could not be imported".takeIf { failed > 0 }
    ).joinToString(", ").ifEmpty { "No EPUB files found" }

    private fun count(number: Int, noun: String) = if (number == 1) "1 $noun" else "$number ${noun}s"
}
