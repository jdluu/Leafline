package com.jdluu.leafline.opds

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DownloadSettings(private val preferences: SharedPreferences) {

    private val _wifiOnly = MutableStateFlow(preferences.getBoolean(KEY_WIFI_ONLY, false))
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    fun setWifiOnly(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        _wifiOnly.value = enabled
    }

    var notificationsExplained: Boolean
        get() = preferences.getBoolean(KEY_EXPLAINED, false)
        set(value) = preferences.edit().putBoolean(KEY_EXPLAINED, value).apply()

    var notificationsRequested: Boolean
        get() = preferences.getBoolean(KEY_REQUESTED, false)
        set(value) = preferences.edit().putBoolean(KEY_REQUESTED, value).apply()

    companion object {
        private const val PREFS_NAME = "leafline_downloads"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_EXPLAINED = "notifications_explained"
        private const val KEY_REQUESTED = "notifications_requested"

        fun fromContext(context: Context) =
            DownloadSettings(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
    }
}
