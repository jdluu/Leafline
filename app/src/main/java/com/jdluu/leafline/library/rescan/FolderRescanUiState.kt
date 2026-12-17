package com.jdluu.leafline.library.rescan

sealed interface FolderRescanUiState {
    data object Idle : FolderRescanUiState
    data object Running : FolderRescanUiState
    data class Done(val summary: RescanSummary) : FolderRescanUiState

    data class Error(val message: String = "Rescan failed unexpectedly") : FolderRescanUiState
}
