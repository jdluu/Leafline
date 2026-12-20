package com.jdluu.leafline.library.backup

import android.content.Context
import android.content.SharedPreferences

class LastBackupStore(private val preferences: SharedPreferences) {

    fun load(): Long? = preferences.getLong(KEY, NEVER).takeIf { it != NEVER }

    fun save(epochMillis: Long) {
        preferences.edit().putLong(KEY, epochMillis).apply()
    }

    companion object {
        private const val KEY = "last_backup_at"
        private const val NEVER = -1L
        internal const val PREFS_NAME = "leafline_prefs"

        fun fromContext(context: Context): LastBackupStore =
            LastBackupStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
    }
}
