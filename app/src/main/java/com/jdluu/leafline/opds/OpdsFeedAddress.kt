package com.jdluu.leafline.opds

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Finds catalog addresses that are themselves a secret.
 *
 * Some servers put an API key in the address, such as Kavita's `/api/opds/<key>`. Anyone
 * holding that address can browse the library, so it must not leave the device in a backup.
 */
object OpdsFeedAddress {

    private val SECRET_NAMES = setOf(
        "apikey", "key", "token", "accesstoken", "authtoken", "auth", "password", "passwd",
        "pass", "pwd", "secret", "sig", "signature", "user", "username"
    )

    private const val MIN_KEY_LENGTH = 16
    private val KEY_CHARACTERS = Regex("[A-Za-z0-9_.~+/=-]+")

    /**
     * [url] without any sign-in written before the host, or null when the rest of the address
     * looks like it holds a key or cannot be read. Removing a key would leave an address that
     * does not work, so the caller leaves the catalog out instead.
     *
     * A long name with digits in it is treated as a key: a catalog left out can be added
     * again, a leaked key cannot be taken back.
     */
    fun withoutSecrets(url: String): String? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        val segments = parsed.pathSegments
        if (segments.any(::looksLikeKey)) return null
        if (segments.zipWithNext().any { (name, value) -> isSecretName(name) && value.isNotBlank() }) return null
        val queryHasSecret = (0 until parsed.querySize).any { index ->
            val value = parsed.queryParameterValue(index).orEmpty()
            value.isNotBlank() && (isSecretName(parsed.queryParameterName(index)) || looksLikeKey(value))
        }
        if (queryHasSecret) return null

        val hasSignIn = parsed.username.isNotEmpty() || parsed.password.isNotEmpty()
        if (!hasSignIn && parsed.fragment == null) return url.trim()
        return parsed.newBuilder().username("").password("").fragment(null).build().toString()
    }

    private fun isSecretName(name: String): Boolean =
        name.lowercase().filter { it.isLetterOrDigit() } in SECRET_NAMES

    private fun looksLikeKey(value: String): Boolean =
        value.length >= MIN_KEY_LENGTH && value.any { it.isDigit() } && KEY_CHARACTERS.matches(value)
}
