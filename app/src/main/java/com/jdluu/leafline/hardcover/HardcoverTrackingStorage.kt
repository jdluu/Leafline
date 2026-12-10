package com.jdluu.leafline.hardcover

import android.content.Context
import android.content.SharedPreferences

/**
 * Remembers the reader's answers per book.
 *
 * Per-book answers live here rather than in the library database on purpose: a Room
 * column would mean a schema migration for what is a small map of exceptions.
 *
 * Keys are book stable ids, which is the same identity the rest of the app uses.
 */
class HardcoverTrackingStorage internal constructor(
    private val prefs: SharedPreferences
) : HardcoverTrackingStore {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    /**
     * True when an earlier version stored the "Off" tracking mode, which meant
     * "stay connected, send nothing". The caller turns the integration's switch off
     * instead, then calls [clearLegacyMode], so removing the mode never starts sending.
     */
    fun legacyModeWasOff(): Boolean = prefs.getString(KEY_LEGACY_MODE, null) == LEGACY_MODE_OFF

    fun clearLegacyMode() {
        if (prefs.contains(KEY_LEGACY_MODE)) prefs.edit().remove(KEY_LEGACY_MODE).apply()
    }

    override fun preferenceFor(stableId: String): HardcoverBookPreference? {
        val stored = prefs.getString(KEY_PREFIX + stableId, null) ?: return null
        return runCatching { HardcoverBookPreference.valueOf(stored) }.getOrNull()
    }

    override fun setPreference(stableId: String, preference: HardcoverBookPreference) {
        prefs.edit().putString(KEY_PREFIX + stableId, preference.name).apply()
    }

    companion object {
        private const val PREFS_NAME = "leafline_hardcover_tracking"
        private const val KEY_LEGACY_MODE = "mode"
        private const val LEGACY_MODE_OFF = "OFF"
        private const val KEY_PREFIX = "book:"
    }
}

/** Seam, kept Android-free at the call sites that only need the rules. */
interface HardcoverTrackingStore {
    fun preferenceFor(stableId: String): HardcoverBookPreference?
    fun setPreference(stableId: String, preference: HardcoverBookPreference)
}
