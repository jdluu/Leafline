package com.jdluu.leafline.hardcover

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.random.Random
import kotlin.random.asKotlinRandom

data class HardcoverTokens(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAtEpochMillis: Long? = null
)

const val TOKEN_EXPIRY_SKEW_MILLIS = 60_000L

fun isAccessTokenExpired(expiresAtEpochMillis: Long?, nowEpochMillis: Long): Boolean {
    val expiry = expiresAtEpochMillis ?: return false
    return nowEpochMillis + TOKEN_EXPIRY_SKEW_MILLIS >= expiry
}

enum class SignInProblem { NOT_STARTED_HERE, REFUSED, MISMATCH, NOT_CONFIGURED, TOKEN_REJECTED, PROFILE_UNREADABLE }

class HardcoverOAuthException(
    message: String,
    val errorCode: String? = null,
    val statusCode: Int? = null,
    val problem: SignInProblem? = null
) : Exception(message) {

    val requiresReauthorization: Boolean
        get() = errorCode == "invalid_grant" || errorCode == "invalid_client"
}

/**
 * Hardcover's OAuth 2.0 authorization-code flow with PKCE.
 *
 * Verified against https://hardcover.app/.well-known/openid-configuration: only
 * `S256` challenges are offered, and `token_endpoint_auth_methods_supported`
 * includes `none`, which is what lets a mobile app run as a public client with no
 * secret. The secret-free design is why PKCE is mandatory here, not optional.
 *
 * No Android or OkHttp types: the network half lives in [HardcoverOAuthClient].
 */
object HardcoverOAuth {

    const val AUTHORIZATION_ENDPOINT = "https://hardcover.app/oauth2/authorize"
    const val TOKEN_ENDPOINT = "https://api.hardcover.app/oauth2/token"
    const val REVOCATION_ENDPOINT = "https://api.hardcover.app/oauth2/revoke"

    const val REDIRECT_URI = "com.jdluu.leafline:/oauth2/callback"

    val SCOPES = listOf(
        "read:me",
        "read:catalog:data",
        "read:library",
        "write:library",
        "offline_access"
    )

    /** RFC 7636 allows 43..128 characters; 32 random bytes encode to 43. */
    private const val VERIFIER_BYTES = 32

    fun createCodeVerifier(random: Random = SecureRandom().asKotlinRandom()): String {
        val bytes = ByteArray(VERIFIER_BYTES)
        random.nextBytes(bytes)
        return bytes.toBase64Url()
    }

    fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(verifier.toByteArray(Charsets.US_ASCII)).toBase64Url()
    }

    fun createState(random: Random = SecureRandom().asKotlinRandom()): String {
        val bytes = ByteArray(VERIFIER_BYTES)
        random.nextBytes(bytes)
        return bytes.toBase64Url()
    }

    fun authorizationUrl(
        clientId: String,
        verifier: String,
        state: String,
        redirectUri: String = REDIRECT_URI
    ): String {
        require(clientId.isNotBlank()) { "A client id is required to authorize" }
        val params = listOf(
            "response_type" to "code",
            "client_id" to clientId,
            "redirect_uri" to redirectUri,
            "scope" to SCOPES.joinToString(" "),
            "state" to state,
            "code_challenge" to codeChallenge(verifier),
            "code_challenge_method" to "S256"
        )
        return AUTHORIZATION_ENDPOINT + "?" + params.joinToString("&") { (k, v) ->
            "$k=${v.percentEncode()}"
        }
    }

    sealed interface Redirect {
        data class Authorized(val code: String, val state: String?) : Redirect
        data class Denied(val error: String, val description: String?) : Redirect
    }

    fun parseRedirect(uri: String): Redirect {
        val query = uri.substringAfter('?', missingDelimiterValue = "")
        val params = query.split('&')
            .filter { it.isNotBlank() }
            .associate { pair ->
                val name = pair.substringBefore('=').percentDecode()
                val value = pair.substringAfter('=', missingDelimiterValue = "").percentDecode()
                name to value
            }

        val error = params["error"]
        if (error != null) {
            return Redirect.Denied(error, params["error_description"])
        }
        val code = params["code"]
        if (code.isNullOrBlank()) {
            return Redirect.Denied("missing_code", "The authorization response carried no code")
        }
        return Redirect.Authorized(code, params["state"]?.takeIf { it.isNotBlank() })
    }

    fun parseTokens(body: String, nowEpochMillis: Long): HardcoverTokens {
        val json = com.google.gson.JsonParser.parseString(body).asJsonObject
        json.get("error")?.takeIf { !it.isJsonNull }?.let { error ->
            val code = error.asString
            val description = json.get("error_description")?.takeIf { !it.isJsonNull }?.asString
            throw HardcoverOAuthException(
                description ?: "Hardcover refused the token request ($code)",
                errorCode = code
            )
        }
        val accessToken = json.get("access_token")?.takeIf { !it.isJsonNull }?.asString
            ?: throw HardcoverOAuthException("Hardcover returned no access token")
        val expiresIn = json.get("expires_in")?.takeIf { !it.isJsonNull }
            ?.let { runCatching { it.asLong }.getOrNull() }

        return HardcoverTokens(
            accessToken = accessToken,
            refreshToken = json.get("refresh_token")?.takeIf { !it.isJsonNull }?.asString,
            expiresAtEpochMillis = expiresIn?.let { nowEpochMillis + it * 1000L }
        )
    }

    private fun ByteArray.toBase64Url(): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(this)

    private fun String.percentEncode(): String =
        java.net.URLEncoder.encode(this, "UTF-8").replace("+", "%20")

    private fun String.percentDecode(): String =
        runCatching { java.net.URLDecoder.decode(this, "UTF-8") }.getOrDefault(this)

}
