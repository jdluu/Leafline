package com.jdluu.leafline.hardcover

import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

class HardcoverOAuthCoordinator(
    private val store: HardcoverConfigPersistence,
    private val oauth: HardcoverOAuthClient?,
    private val api: HardcoverApi,
    private val clientId: String,
    internal val random: Random = SecureRandom().asKotlinRandom(),
    private val clock: () -> Long = System::currentTimeMillis
) {

    val isConfigured: Boolean
        get() = clientId.isNotBlank() && oauth != null

    fun startAuthorization(): String? {
        if (!isConfigured) return null

        val verifier = HardcoverOAuth.createCodeVerifier(random)
        val state = HardcoverOAuth.createState(random)
        store.savePendingAuth(HardcoverPendingAuth(verifier = verifier, state = state))
        return HardcoverOAuth.authorizationUrl(clientId = clientId, verifier = verifier, state = state)
    }

    suspend fun completeAuthorization(redirectUri: String): HardcoverConfig {
        val pending = store.takePendingAuth()
            ?: throw HardcoverOAuthException(
                "This sign-in was not started here, or it has already been used. Try connecting again.",
                problem = SignInProblem.NOT_STARTED_HERE
            )

        when (val redirect = HardcoverOAuth.parseRedirect(redirectUri)) {
            is HardcoverOAuth.Redirect.Denied -> throw HardcoverOAuthException(
                redirect.description ?: "Hardcover sign-in was refused (${redirect.error})",
                errorCode = redirect.error,
                problem = SignInProblem.REFUSED
            )

            is HardcoverOAuth.Redirect.Authorized -> {
                if (redirect.state != pending.state) {
                    throw HardcoverOAuthException(
                        "The sign-in response did not match the request. Try connecting again.",
                        problem = SignInProblem.MISMATCH
                    )
                }

                val client = oauth ?: throw HardcoverOAuthException(
                    "Hardcover sign-in is not configured in this build",
                    problem = SignInProblem.NOT_CONFIGURED
                )
                val tokens = client.exchangeCode(code = redirect.code, verifier = pending.verifier)

                val userId = try {
                    api.userId(tokens.accessToken)
                } catch (e: HardcoverException) {
                    throw HardcoverOAuthException(
                        if (e.isUnauthorized) {
                            "Hardcover issued a token that was not accepted. Try connecting again."
                        } else {
                            e.message ?: "Could not read the Hardcover profile"
                        },
                        statusCode = e.statusCode,
                        problem = if (e.isUnauthorized) SignInProblem.TOKEN_REJECTED else SignInProblem.PROFILE_UNREADABLE
                    )
                }

                val config = HardcoverConfig.oauth(tokens = tokens, userId = userId, enabled = false)
                store.save(config)
                HardcoverConfigStore.config = config
                return config
            }
        }
    }

    suspend fun disconnect() {
        val config = store.load()
        if (config != null) {
            val revocable = config.refreshToken ?: config.token
            if (revocable.isNotBlank()) oauth?.revoke(revocable)
        }
        store.clear()
        HardcoverConfigStore.config = null
    }
}
