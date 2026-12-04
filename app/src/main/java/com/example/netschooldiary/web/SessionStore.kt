package com.example.netschooldiary.web

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.netschooldiary.ui.theme.AppAccentMode
import com.example.netschooldiary.ui.theme.AppThemeMode

data class SessionData(
    val baseUrl: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val studentId: String? = null,
) {
    fun isExpired(): Boolean = System.currentTimeMillis() >= expiresAtMs - 60_000L
}

/** Хранит OAuth2-токены мобильного API в зашифрованном виде и локальную тему интерфейса. Пароль от Госуслуг нигде не хранится. */
class SessionStore(context: Context) {
    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "session_v2",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.recoverCatching {
        context.deleteSharedPreferences("session_v2")
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "session_v2",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse {
        context.getSharedPreferences("session_v2_compat", Context.MODE_PRIVATE)
    }

    private val uiPrefs = context.getSharedPreferences("ui_settings", Context.MODE_PRIVATE)

    fun save(s: SessionData) {
        prefs.edit()
            .putString("baseUrl", s.baseUrl)
            .putString("accessToken", s.accessToken)
            .putString("refreshToken", s.refreshToken)
            .putLong("expiresAtMs", s.expiresAtMs)
            .putString("studentId", s.studentId)
            .apply()
    }

    fun load(): SessionData? {
        val access = prefs.getString("accessToken", null) ?: return null
        val refresh = prefs.getString("refreshToken", null) ?: return null
        val base = prefs.getString("baseUrl", null) ?: Config.SGO_URL
        val exp = prefs.getLong("expiresAtMs", 0L)
        val studentId = prefs.getString("studentId", null)
        return SessionData(base, access, refresh, exp, studentId)
    }

    fun clear() = prefs.edit().clear().apply()

    fun loadTheme(): AppThemeMode = AppThemeMode.fromId(uiPrefs.getString("theme_mode", null))

    fun saveTheme(mode: AppThemeMode) {
        uiPrefs.edit().putString("theme_mode", mode.id).apply()
    }

    fun loadAccent(): AppAccentMode = AppAccentMode.fromId(uiPrefs.getString("accent_mode", null))

    fun saveAccent(mode: AppAccentMode) {
        uiPrefs.edit().putString("accent_mode", mode.id).apply()
    }

    fun isNotificationsEnabled(): Boolean = uiPrefs.getBoolean("notifications_enabled", true)

    fun setNotificationsEnabled(enabled: Boolean) {
        uiPrefs.edit().putBoolean("notifications_enabled", enabled).apply()
    }

    fun isGlassEffectEnabled(): Boolean = uiPrefs.getBoolean("glass_effect_enabled", true)

    fun setGlassEffectEnabled(enabled: Boolean) {
        uiPrefs.edit().putBoolean("glass_effect_enabled", enabled).apply()
    }
}
