package com.ghostkey.relay.service

import android.content.Context
import android.content.SharedPreferences
import com.ghostkey.relay.tor.ArtiRelayNative
import com.ghostkey.relay.tor.OnionServiceMode
import com.ghostkey.relay.tor.TransportBackendType

/**
 * Local operator UI/lifecycle preferences only.
 *
 * Never stores message contents, dropIds, readTokens, or peer metadata.
 */
object RelayPreferences {
    private const val PREFS_NAME = "ghost_relay_prefs"
    private const val KEY_MODE = "mode"
    private const val KEY_BACKEND = "backend"
    private const val KEY_ORBOT_ONION = "orbot_onion_host"
    private const val KEY_PERSISTENT_ID = "persistent_identity"
    private const val KEY_AUTO_START_BOOT = "auto_start_on_boot"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_LANG = "language_code"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getMode(context: Context): OnionServiceMode {
        val raw = prefs(context).getString(KEY_MODE, null)
        return runCatching { raw?.let { OnionServiceMode.valueOf(it) } }.getOrNull()
            ?: OnionServiceMode.SPARE_DEVICE
    }

    fun setMode(context: Context, mode: OnionServiceMode) {
        prefs(context).edit().putString(KEY_MODE, mode.name).apply()
    }

    fun getBackendType(context: Context): TransportBackendType {
        val raw = prefs(context).getString(KEY_BACKEND, null)
        val parsed = runCatching { raw?.let { TransportBackendType.valueOf(it) } }.getOrNull()
        if (parsed != null) return parsed
        return if (ArtiRelayNative.isNativeLibraryAvailable) {
            TransportBackendType.EMBEDDED_ARTI
        } else {
            TransportBackendType.LOOPBACK_LOCAL
        }
    }

    fun setBackendType(context: Context, type: TransportBackendType) {
        prefs(context).edit().putString(KEY_BACKEND, type.name).apply()
    }

    fun getOrbotOnionHost(context: Context): String =
        prefs(context).getString(KEY_ORBOT_ONION, "").orEmpty()

    fun setOrbotOnionHost(context: Context, host: String) {
        prefs(context).edit().putString(KEY_ORBOT_ONION, host.trim()).apply()
    }

    fun isPersistentIdentity(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PERSISTENT_ID, true)

    fun setPersistentIdentity(context: Context, persistent: Boolean) {
        prefs(context).edit().putBoolean(KEY_PERSISTENT_ID, persistent).apply()
    }

    fun isAutoStartOnBootEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_START_BOOT, false)

    fun setAutoStartOnBootEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_START_BOOT, enabled).apply()
        BootCompletedReceiver.setEnabled(context, enabled)
    }

    fun isDarkTheme(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DARK_THEME, true)

    fun setDarkTheme(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    fun getLanguageCode(context: Context): String =
        prefs(context).getString(KEY_LANG, "en").orEmpty().ifBlank { "en" }

    fun setLanguageCode(context: Context, lang: String) {
        val normalized = if (lang.equals("ar", ignoreCase = true)) "ar" else "en"
        prefs(context).edit().putString(KEY_LANG, normalized).apply()
    }
}
