package com.jdluu.leafline.hardcover

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface HardcoverSignIn {
    data object Waiting : HardcoverSignIn

    data object NoReply : HardcoverSignIn

    data object Finishing : HardcoverSignIn

    data class Connected(val userId: Int?) : HardcoverSignIn

    data class Failed(val message: String) : HardcoverSignIn
}

object HardcoverSignInProgress {
    private val _state = MutableStateFlow<HardcoverSignIn?>(null)
    val state: StateFlow<HardcoverSignIn?> = _state.asStateFlow()

    fun started() {
        _state.value = HardcoverSignIn.Waiting
    }

    fun redirectReceived() {
        _state.value = HardcoverSignIn.Finishing
    }

    fun connected(userId: Int?) {
        _state.value = HardcoverSignIn.Connected(userId)
    }

    fun failed(message: String) {
        _state.value = HardcoverSignIn.Failed(message)
    }

    fun returnedWithoutReply() {
        _state.compareAndSet(HardcoverSignIn.Waiting, HardcoverSignIn.NoReply)
    }

    fun clear() {
        _state.value = null
    }
}
