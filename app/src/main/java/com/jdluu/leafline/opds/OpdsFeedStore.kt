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

/**
 * Manages default catalog feeds and persistent user-added custom OPDS feeds.
 */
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

        /** Where an unreadable feed list is set aside before anything overwrites it. */
        internal const val KEY_UNREADABLE_FEEDS = "custom_opds_feeds_unreadable_json"

        /** Marks a stored credential as encrypted; anything else is legacy plaintext. */
        private const val ENC_PREFIX = "enc:v1:"

        private fun defaultCipher(): SecretCipher = FallbackSecretCipher(
            primary = KeystoreSecretCipher(KEY_ALIAS),
            fallback = KeystoreSecretCipher()
        )

        fun fromContext(context: Context): OpdsFeedStore =
            OpdsFeedStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

        /** Injects the cipher so storage is testable without an Android Keystore. */
        internal fun fromContext(context: Context, cipher: SecretCipher): OpdsFeedStore =
            OpdsFeedStore(
                prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                cipher = cipher
            )
    }

    /**
     * Remembers which catalog the reader was last browsing so the choice survives a restart.
     */
    fun loadSelectedFeedId(): String? = prefs.getString(KEY_SELECTED_FEED, null)

    fun saveSelectedFeedId(id: String) {
        prefs.edit().putString(KEY_SELECTED_FEED, id).apply()
    }

    /** Drops the remembered catalog, so a deleted row does not leave a dead id behind. */
    fun clearSelectedFeedId() {
        prefs.edit().remove(KEY_SELECTED_FEED).apply()
    }

    /**
     * Loads the catalogs the reader has saved. There are none by default: the app ships
     * no catalog it does not control, and browsing starts from an empty state.
     */
    fun loadFeeds(): List<OpdsFeedSource> = loadCustomFeedsOnly()

    /**
     * Adds a custom OPDS feed. Returns the saved [OpdsFeedSource].
     *
     * A feed whose URL is already saved is updated in place, keeping its id, so re-adding
     * an address from the 401 screen cannot leave two rows for the same catalog.
     * An omitted credential leaves the stored one alone, because the add form is also the
     * only place to fix a title, and clearing the account would make the row useless.
     */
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

    /**
     * Changes a saved catalog in place, keeping its id and so its selection. As in
     * [addCustomFeed], a blank credential keeps the stored one, but only while the
     * address stays on the same server: a password must never follow a catalog to a
     * host it was not given to. Another row already at the new address is folded into
     * this one. Returns null when no catalog has that id.
     */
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

    /**
     * Removes the stored credentials from a custom feed, keeping the row, its id, title,
     * URL and selection. Returns false when no custom feed has that id. A second call on
     * an already-cleared row succeeds without writing.
     */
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

    /**
     * Removes a custom feed by ID. Built-in feeds cannot be removed.
     */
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

    /** The stored list, or null when it cannot be read as one. */
    private fun parseFeeds(json: String): List<OpdsFeedSource>? = try {
        val type = object : TypeToken<List<OpdsFeedSource>>() {}.type
        gson.fromJson<List<OpdsFeedSource>>(json, type)
    } catch (_: Exception) {
        null
    }

    /**
     * Writes the list. When the stored list could not be read, it is copied aside first:
     * an unreadable file loads as no catalogs, and saving one new catalog over it would
     * otherwise delete every catalog the reader had saved.
     */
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

    /**
     * Reads a credential, accepting values written before encryption existed.
     * A value without the prefix is legacy plaintext from an older install and is
     * re-encrypted the next time anything is saved.
     */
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
