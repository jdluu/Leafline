package com.jdluu.leafline.hardcover

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a Hardcover sign-in started from Settings stands, so the form can say so. */
sealed interface HardcoverSignIn {
    /** The browser is open on Hardcover's page and nothing has come back yet. */
    data object Waiting : HardcoverSignIn

    /** The reader came back to Leafline, but the browser never handed the sign-in back. */
    data object NoReply : HardcoverSignIn

    /** Hardcover handed the sign-in back and Leafline is finishing it. */
    data object Finishing : HardcoverSignIn

    data class Connected(val userId: Int?) : HardcoverSignIn

    /** [message] is already in Leafline's own words. */
    data class Failed(val message: String) : HardcoverSignIn
}

/**
 * The sign-in the Settings form is following. It lives outside the form because the
 * browser hands the result to the activity, and the process can restart while the
 * reader is away; a fresh process simply starts with no sign-in to report.
 */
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

    /**
     * The reader is back in Leafline. Called after a short wait, so a redirect that is on
     * its way wins; only a sign-in still waiting then is reported as unanswered.
     */
    fun returnedWithoutReply() {
        _state.compareAndSet(HardcoverSignIn.Waiting, HardcoverSignIn.NoReply)
    }

    fun clear() {
        _state.value = null
    }
}
