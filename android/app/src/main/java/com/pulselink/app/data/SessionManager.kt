package com.pulselink.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

class SessionManager(context: Context) {
    private val prefs: SharedPreferences = runCatching {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        EncryptedSharedPreferences.create(
            "pulselink_secure_prefs",
            masterKeyAlias,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences("pulselink_prefs", Context.MODE_PRIVATE)
    }

    var token: String
        get() = prefs.getString("token", "") ?: ""
        set(value) = prefs.edit().putString("token", value).apply()

    var serverUrl: String
        get() = (prefs.getString("server_url", "https://pulselink.up.railway.app") ?: "https://pulselink.up.railway.app").trim().trimEnd('/')
        set(value) = prefs.edit().putString("server_url", value.trim().trimEnd('/')).apply()

    var darkTheme: Boolean
        get() = prefs.getBoolean("dark_theme", true)
        set(value) = prefs.edit().putBoolean("dark_theme", value).apply()

    var devMode: Boolean
        get() = prefs.getBoolean("dev_mode", false)
        set(value) = prefs.edit().putBoolean("dev_mode", value).apply()

    var notifMessages: Boolean
        get() = prefs.getBoolean("notif_messages", true)
        set(value) = prefs.edit().putBoolean("notif_messages", value).apply()

    var notifCalls: Boolean
        get() = prefs.getBoolean("notif_calls", true)
        set(value) = prefs.edit().putBoolean("notif_calls", value).apply()

    var notifSound: Boolean
        get() = prefs.getBoolean("notif_sound", true)
        set(value) = prefs.edit().putBoolean("notif_sound", value).apply()

    var appLanguage: String
        get() = prefs.getString("app_language", "uz") ?: "uz"
        set(value) = prefs.edit().putString("app_language", value).apply()

    fun clearAuth() {
        prefs.edit().remove("token").apply()
    }
}
