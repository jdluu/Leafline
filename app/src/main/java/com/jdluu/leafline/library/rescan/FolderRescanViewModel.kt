package com.jdluu.leafline.library.rescan

import com.jdluu.leafline.runCatchingUnlessCancelled
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class FolderRescanViewModel(
    private val runner: FolderRescanRunner,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _state = MutableStateFlow<FolderRescanUiState>(FolderRescanUiState.Idle)
    val state: StateFlow<FolderRescanUiState> = _state.asStateFlow()

    fun rescanAll(folderUris: List<String>) {
        viewModelScope.launch(ioDispatcher) {
            _state.value = FolderRescanUiState.Running
            _state.value = runCatchingUnlessCancelled { runner.rescanAll(folderUris) }
                .fold(
                    onSuccess = { FolderRescanUiState.Done(it) },
                    onFailure = { FolderRescanUiState.Error(it.message.orEmpty()) }
                )
        }
    }

    fun rescanOne(folderUri: String) {
        viewModelScope.launch(ioDispatcher) {
            _state.value = FolderRescanUiState.Running
            _state.value = runCatchingUnlessCancelled { runner.rescanOne(folderUri) }
                .fold(
                    onSuccess = { result ->
                        FolderRescanUiState.Done(
                            RescanSummary(
                                folderResults = listOf(result),
                                totals = when (result) {
                                    is FolderRescanResult.Success -> result.counts
                                    is FolderRescanResult.Failed -> RescanCounts()
                                }
                            )
                        )
                    },
                    onFailure = { FolderRescanUiState.Error(it.message.orEmpty()) }
                )
        }
    }
}
