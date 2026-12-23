package com.jdluu.leafline.hardcover

import android.content.Context
import android.content.SharedPreferences

class HardcoverTrackingStorage internal constructor(
    private val prefs: SharedPreferences
) : HardcoverTrackingStore {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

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

    override fun isEditionMissing(stableId: String): Boolean = prefs.getBoolean(KEY_MISSING_PREFIX + stableId, false)

    override fun setEditionMissing(stableId: String, missing: Boolean) {
        if (missing == isEditionMissing(stableId)) return
        prefs.edit().apply {
            if (missing) putBoolean(KEY_MISSING_PREFIX + stableId, true) else remove(KEY_MISSING_PREFIX + stableId)
        }.apply()
    }

    companion object {
        private const val PREFS_NAME = "leafline_hardcover_tracking"
        private const val KEY_LEGACY_MODE = "mode"
        private const val LEGACY_MODE_OFF = "OFF"
        private const val KEY_PREFIX = "book:"
        private const val KEY_MISSING_PREFIX = "missing:"
    }
}

interface HardcoverTrackingStore {
    fun preferenceFor(stableId: String): HardcoverBookPreference?
    fun setPreference(stableId: String, preference: HardcoverBookPreference)
    fun isEditionMissing(stableId: String): Boolean
    fun setEditionMissing(stableId: String, missing: Boolean)
}
