package com.jdluu.leafline.hardcover

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HardcoverAuthMethod {
    NONE,

    OAUTH
}

data class HardcoverConfig(
    val token: String = "",
    val enabled: Boolean = false,
    val userId: Int? = null,
    val authMethod: HardcoverAuthMethod = HardcoverAuthMethod.NONE,
    val refreshToken: String? = null,
    val accessExpiresAtEpochMillis: Long? = null
) {

    val needsReauthorization: Boolean
        get() = authMethod == HardcoverAuthMethod.OAUTH &&
            token.isBlank()

    companion object {
        fun oauth(tokens: HardcoverTokens, userId: Int? = null, enabled: Boolean = false) =
            HardcoverConfig(
                token = tokens.accessToken,
                enabled = enabled,
                userId = userId,
                authMethod = HardcoverAuthMethod.OAUTH,
                refreshToken = tokens.refreshToken,
                accessExpiresAtEpochMillis = tokens.expiresAtEpochMillis
            )
    }
}

object HardcoverConfigStore {
    private val _state = MutableStateFlow<HardcoverConfig?>(null)
    val state: StateFlow<HardcoverConfig?> = _state.asStateFlow()

    var config: HardcoverConfig?
        get() = _state.value
        set(value) {
            _state.value = value
        }
}

data class HardcoverPendingAuth(
    val verifier: String,
    val state: String
)

interface HardcoverConfigPersistence {
    fun load(): HardcoverConfig?
    fun save(config: HardcoverConfig)
    fun clear()

    fun savePendingAuth(pending: HardcoverPendingAuth)
    fun takePendingAuth(): HardcoverPendingAuth?
    fun clearPendingAuth()
}
