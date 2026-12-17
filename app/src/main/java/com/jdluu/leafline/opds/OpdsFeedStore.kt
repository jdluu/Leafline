package com.jdluu.leafline.opds

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.jdluu.leafline.opds.model.OpdsFeedSource
import com.jdluu.leafline.storage.FallbackSecretCipher
import com.jdluu.leafline.storage.KeystoreSecretCipher
import com.jdluu.leafline.storage.SecretCipher
import java.util.UUID

class OpdsFeedStore internal constructor(
    private val prefs: SharedPreferences,
    private val gson: Gson = Gson(),
    private val cipher: SecretCipher = defaultCipher()
) {

    companion object {
        internal const val KEY_ALIAS = "leafline_opds_feeds"
        private const val PREFS_NAME = "leafline_opds_feeds"
        private const val KEY_CUSTOM_FEEDS = "custom_opds_feeds_json"
        private const val KEY_SELECTED_FEED = "opds_selected_feed_id"

        internal const val KEY_UNREADABLE_FEEDS = "custom_opds_feeds_unreadable_json"

        private const val ENC_PREFIX = "enc:v1:"

        private fun defaultCipher(): SecretCipher = FallbackSecretCipher(
            primary = KeystoreSecretCipher(KEY_ALIAS),
            fallback = KeystoreSecretCipher()
        )

        fun fromContext(context: Context): OpdsFeedStore =
            OpdsFeedStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

        internal fun fromContext(context: Context, cipher: SecretCipher): OpdsFeedStore =
            OpdsFeedStore(
                prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                cipher = cipher
            )
    }

    fun loadSelectedFeedId(): String? = prefs.getString(KEY_SELECTED_FEED, null)

    fun saveSelectedFeedId(id: String) {
        prefs.edit().putString(KEY_SELECTED_FEED, id).apply()
    }

    fun clearSelectedFeedId() {
        prefs.edit().remove(KEY_SELECTED_FEED).apply()
    }

    fun loadFeeds(): List<OpdsFeedSource> = loadCustomFeedsOnly()

    fun addCustomFeed(
        title: String,
        url: String,
        username: String? = null,
        password: String? = null,
        authToken: String? = null
    ): OpdsFeedSource {
        val trimmedTitle = title.trim().ifEmpty { "Custom catalog" }
        val trimmedUrl = url.trim()

        val currentCustom = loadCustomFeedsOnly().toMutableList()
        val index = currentCustom.indexOfFirst { it.url == trimmedUrl }
        val existing = currentCustom.getOrNull(index)
        val saved = OpdsFeedSource(
            id = existing?.id ?: UUID.randomUUID().toString(),
            title = trimmedTitle,
            url = trimmedUrl,
            isBuiltIn = false,
            description = "Custom OPDS feed",
            username = username?.trim()?.ifBlank { null } ?: existing?.username,
            password = password?.ifBlank { null } ?: existing?.password,
            authToken = authToken?.trim()?.ifBlank { null } ?: existing?.authToken
        )
        if (index >= 0) currentCustom[index] = saved else currentCustom.add(saved)

        saveCustomFeeds(currentCustom)
        return saved
    }

    fun updateCustomFeed(
        id: String,
        title: String,
        url: String,
        username: String? = null,
        password: String? = null,
        authToken: String? = null
    ): OpdsFeedSource? {
        val trimmedUrl = url.trim()
        val currentCustom = loadCustomFeedsOnly().toMutableList()
        val existing = currentCustom.firstOrNull { it.id == id } ?: return null
        val keepSecrets = OpdsAuthScope.sameOrigin(existing.url, trimmedUrl)
        val saved = existing.copy(
            title = title.trim().ifEmpty { "Custom catalog" },
            url = trimmedUrl,
            username = username?.trim()?.ifBlank { null } ?: existing.username.takeIf { keepSecrets },
            password = password?.ifBlank { null } ?: existing.password.takeIf { keepSecrets },
            authToken = authToken?.trim()?.ifBlank { null } ?: existing.authToken.takeIf { keepSecrets }
        )
        val updated = currentCustom
            .filterNot { it.id != id && it.url == trimmedUrl }
            .map { if (it.id == id) saved else it }
        saveCustomFeeds(updated)
        return saved
    }

    fun clearCredentials(id: String): Boolean {
        val currentCustom = loadCustomFeedsOnly().toMutableList()
        val index = currentCustom.indexOfFirst { it.id == id }
        if (index < 0) return false
        val existing = currentCustom[index]
        if (!existing.hasAuth) return true
        currentCustom[index] = existing.copy(username = null, password = null, authToken = null)
        saveCustomFeeds(currentCustom)
        return true
    }

    fun removeCustomFeed(id: String): Boolean {
        val currentCustom = loadCustomFeedsOnly().toMutableList()
        val removed = currentCustom.removeAll { it.id == id }
        if (removed) {
            saveCustomFeeds(currentCustom)
        }
        return removed
    }

    private fun loadCustomFeedsOnly(): List<OpdsFeedSource> {
        val customJson = prefs.getString(KEY_CUSTOM_FEEDS, null) ?: return emptyList()
        return parseFeeds(customJson)?.map(::withDecryptedCredentials) ?: emptyList()
    }

    private fun parseFeeds(json: String): List<OpdsFeedSource>? = try {
        val type = object : TypeToken<List<OpdsFeedSource>>() {}.type
        gson.fromJson<List<OpdsFeedSource>>(json, type)
    } catch (_: Exception) {
        null
    }

    private fun saveCustomFeeds(feeds: List<OpdsFeedSource>) {
        val sealed = feeds.map { feed ->
            feed.copy(
                password = seal(feed.password),
                authToken = seal(feed.authToken)
            )
        }
        val editor = prefs.edit()
        val previous = prefs.getString(KEY_CUSTOM_FEEDS, null)
        if (previous != null && parseFeeds(previous) == null) {
            editor.putString(KEY_UNREADABLE_FEEDS, previous)
        }
        editor.putString(KEY_CUSTOM_FEEDS, gson.toJson(sealed)).apply()
    }

    /**
     * Encrypts a credential for disk. Blank stays null so Gson omits the field. The value
     * itself is kept as typed: a password may begin or end with a space.
     */
    private fun seal(value: String?): String? {
        val plain = value?.takeIf { it.isNotBlank() } ?: return null
        return ENC_PREFIX + cipher.encrypt(plain)
    }

    private fun unseal(stored: String?): String? {
        if (stored.isNullOrBlank()) return null
        return if (stored.startsWith(ENC_PREFIX)) {
            cipher.decrypt(stored.removePrefix(ENC_PREFIX))
        } else {
            stored
        }
    }

    private fun withDecryptedCredentials(feed: OpdsFeedSource): OpdsFeedSource = feed.copy(
        password = unseal(feed.password),
        authToken = unseal(feed.authToken)
    )
}
