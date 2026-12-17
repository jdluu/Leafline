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

enum class ImportStage { IMPORTING_BOOKS, IMPORTING_FOLDER, SCANNING_FOLDER }

data class ImportProgress(
    val stage: ImportStage,
    val processed: Int = 0,
    val total: Int? = null
)

data class ImportCounts(val added: Int = 0, val alreadyThere: Int = 0, val failed: Int = 0)

data class ImportReport(val counts: ImportCounts, val failures: List<SafStageResult.Failed>)

sealed interface ImportMessage {
    data class Finished(val counts: ImportCounts) : ImportMessage
    data class Stopped(val detail: String?) : ImportMessage
}

class LibraryImportRunner(
    private val scope: CoroutineScope,
    private val seedOccupied: suspend () -> MutableMap<String, String>,
    private val scanFolder: suspend (folderUri: String) -> List<String>,
    private val stage: suspend (documentUri: String, occupied: MutableMap<String, String>) -> SafStageResult,
    private val addToLibrary: suspend (LibraryBook) -> Boolean
) {
    private val mutex = Mutex()

    private val _progress = MutableStateFlow<ImportProgress?>(null)
    val progress: StateFlow<ImportProgress?> = _progress.asStateFlow()

    private val _messages = Channel<ImportMessage>(Channel.BUFFERED)

    val messages: Flow<ImportMessage> = _messages.receiveAsFlow()

    private val _problems = MutableStateFlow<List<ImportReport>>(emptyList())

    val problems: StateFlow<List<ImportReport>> = _problems.asStateFlow()

    fun dismissProblem() = _problems.update { it.drop(1) }

    private val _toOpen = Channel<String>(Channel.BUFFERED)

    val toOpen: Flow<String> = _toOpen.receiveAsFlow()

    fun importFiles(documentUris: List<String>) = run(ImportStage.IMPORTING_BOOKS) { documentUris }

    fun importAndOpen(documentUri: String) =
        run(ImportStage.IMPORTING_BOOKS, onImported = { _toOpen.trySend(it.fileHash) }) { listOf(documentUri) }

    fun importFolder(folderUri: String) = run(ImportStage.IMPORTING_FOLDER) {
        _progress.value = ImportProgress(ImportStage.SCANNING_FOLDER)
        scanFolder(folderUri)
    }

    private fun run(
        stage: ImportStage,
        onImported: (LibraryBook) -> Unit = {},
        documents: suspend () -> List<String>
    ) {
        scope.launch {
            mutex.withLock {
                try {
                    val report = importAll(stage, documents(), onImported)
                    if (report.failures.isEmpty()) {
                        _messages.trySend(ImportMessage.Finished(report.counts))
                    } else {
                        _problems.update { it + report }
                    }
                } catch (e: Exception) {
                    _messages.trySend(ImportMessage.Stopped(com.jdluu.leafline.knownStorageFailure(e)))
                } finally {
                    _progress.value = null
                }
            }
        }
    }

    private suspend fun importAll(
        stage: ImportStage,
        documents: List<String>,
        onImported: (LibraryBook) -> Unit
    ): ImportReport {
        val occupied = seedOccupied()
        var added = 0
        var alreadyThere = 0
        val failures = mutableListOf<SafStageResult.Failed>()
        _progress.value = ImportProgress(stage, 0, documents.size.takeIf { it > 0 })
        documents.forEachIndexed { index, document ->
            when (val result = stage(document, occupied)) {
                is SafStageResult.Imported -> {
                    if (addToLibrary(result.book)) added++ else alreadyThere++
                    onImported(result.book)
                }
                is SafStageResult.Failed -> failures += result
            }
            _progress.value = ImportProgress(stage, index + 1, documents.size)
        }
        return ImportReport(ImportCounts(added, alreadyThere, failures.size), failures)
    }
}
