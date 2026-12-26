package com.ghostkey.app.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.ghostkey.app.audio.AudioRecorderManager
import com.ghostkey.app.crypto.PersistedReplayState
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.crypto.PinMetadata
import com.ghostkey.app.crypto.ReplayPersistence
import com.ghostkey.app.crypto.ReplayStateCodec
import com.ghostkey.app.crypto.StandalonePgpEngine
import com.ghostkey.app.security.PinLockoutState
import com.ghostkey.app.security.PinLockoutStore
import com.ghostkey.app.ui.screens.chats.shredPdfCacheDirectory
import com.ghostkey.app.util.GhostKeyUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

internal data class AppPreferencesSnapshot(
    val relayUrl: String,
    val useTorSocks: Boolean,
    val keepAlive: Boolean,
    val orbotSocksPort: Int,
    val ephemeralMode: Boolean,
    val lockEnabled: Boolean,
    val hasCompletedOnboarding: Boolean,
    val userAlias: String,
    val appPinHash: String?,
    val duressPinHash: String?,
    val pinSaltHex: String?,
    val offlineBleMeshEnabled: Boolean = false,
    val offlineWifiDirectEnabled: Boolean = false,
    val languageCode: String = "en",
    val themeMode: String = "light",
    val allowContactRequests: Boolean = true,
    val allowUnverifiedMessages: Boolean = false,
    val scrambleKeypad: Boolean = false,
    val biometricUnlockEnabled: Boolean = true,
    val backupRelayUrl: String = "",
    val splitRoutingEnabled: Boolean = false,
    val e2eeReceiptsEnabled: Boolean = true,
    val persistScheduledMessages: Boolean = false,
    val avatarPrivacyMode: String = AvatarPrivacyMode.ALL_VERIFIED.code,
    val avatarPrivacyDropIds: Set<String> = emptySet(),
    val quickReactionsJson: String? = null,
    val chatFoldersJson: String? = null,
    val fontScale: String = AppFontScale.DEFAULT.code,
    val useSystemFont: Boolean = false,
    val lastUnlockMethod: String = LastUnlockMethod.PIN.code,
    val savedMessagesEnabled: Boolean = false
)

/**
 * Manages identity persistence in [SecureStore] (AES-256-GCM backed by AndroidKeyStore),
 * preference storage, and salted PBKDF2 PIN hashing.
 */
internal class IdentityRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("ghostkey_prefs", Context.MODE_PRIVATE)
    private val seqMap = ConcurrentHashMap<String, Long>()
    private var seqLoaded = false
    private val secureStore = SecureStore(appContext)
    private val persistExecutor = Executors.newSingleThreadExecutor()
    private val persistDispatcher = persistExecutor.asCoroutineDispatcher()
    private val secureRandom = SecureRandom()

    companion object {
        private const val TAG = "IdentityRepository"
        private const val LEGACY_PIN_SALT = "ghostkey-pin-salt-v2"
        private const val LEGACY_SEQ_PREFS = "ghostkey_seq_prefs"
        private const val MAX_SAFE_SEQ = 9_007_199_254_740_991L
        private const val PBKDF2_ITERATIONS = 65_536
        private const val PBKDF2_KEY_BITS = 256
    }

    fun readPreferences(defaultSocksPort: Int): AppPreferencesSnapshot = AppPreferencesSnapshot(
        relayUrl = prefs.getString("relay_url", "") ?: "",
        useTorSocks = prefs.getBoolean("use_tor", true),
        keepAlive = prefs.getBoolean("keep_alive", true),
        orbotSocksPort = prefs.getInt("orbot_socks_port", defaultSocksPort),
        ephemeralMode = prefs.getBoolean("ephemeral_mode", false),
        lockEnabled = prefs.getBoolean("lock_enabled", false),
        hasCompletedOnboarding = prefs.getBoolean("has_completed_onboarding", false),
        userAlias = prefs.getString("user_alias", "") ?: "",
        appPinHash = prefs.getString("app_pin_hash", null),
        duressPinHash = prefs.getString("duress_pin_hash", null),
        pinSaltHex = prefs.getString("pin_salt_hex", null),
        offlineBleMeshEnabled = prefs.getBoolean("offline_ble_mesh_enabled", false),
        offlineWifiDirectEnabled = prefs.getBoolean("offline_wifi_direct_enabled", false),
        languageCode = prefs.getString("ui_language", null)
            ?: if (java.util.Locale.getDefault().language.equals("ar", ignoreCase = true)) "ar" else "en",
        themeMode = prefs.getString("ui_theme_mode", "light") ?: "light",
        allowContactRequests = prefs.getBoolean("allow_contact_requests", true),
        allowUnverifiedMessages = prefs.getBoolean("allow_unverified_messages", false),
        scrambleKeypad = prefs.getBoolean("scramble_keypad", false),
        biometricUnlockEnabled = prefs.getBoolean("biometric_unlock_enabled", true),
        backupRelayUrl = prefs.getString("backup_relay_url", "") ?: "",
        splitRoutingEnabled = prefs.getBoolean("split_routing_enabled", false),
        e2eeReceiptsEnabled = prefs.getBoolean("e2ee_receipts_enabled", true),
        persistScheduledMessages = prefs.getBoolean("persist_scheduled_messages", false),
        avatarPrivacyMode = prefs.getString("avatar_privacy_mode", AvatarPrivacyMode.ALL_VERIFIED.code)
            ?: AvatarPrivacyMode.ALL_VERIFIED.code,
        avatarPrivacyDropIds = prefs.getStringSet("avatar_privacy_drop_ids", emptySet())?.toSet() ?: emptySet(),
        quickReactionsJson = prefs.getString("quick_reactions_json", null),
        chatFoldersJson = if (prefs.getBoolean("ephemeral_mode", false)) null else prefs.getString("chat_folders_json", null),
        fontScale = prefs.getString("ui_font_scale", AppFontScale.DEFAULT.code) ?: AppFontScale.DEFAULT.code,
        useSystemFont = prefs.getBoolean("ui_use_system_font", false),
        lastUnlockMethod = prefs.getString("last_unlock_method", LastUnlockMethod.PIN.code) ?: LastUnlockMethod.PIN.code,
        savedMessagesEnabled = prefs.getBoolean("saved_messages_enabled", false)
    )

    fun hasStoredIdentity(): Boolean = secureStore.hasIdentity()

    suspend fun loadIdentity(): StoredIdentity = withContext(persistDispatcher) {
        secureStore.load()
    }

    suspend fun loadPinMetadata(): PinMetadata? = withContext(persistDispatcher) {
        secureStore.loadPinMetadata()
    }

    fun unlockVaultWithPin(pin: String, enableDeviceAuth: Boolean = false): Boolean =
        secureStore.unlockWithPin(pin, enableDeviceAuth)

    fun unlockVaultWithDeviceAuth(): Boolean =
        secureStore.unlockWithDeviceAuth()

    fun configureVaultLock(
        lockEnabled: Boolean,
        appPin: String? = null,
        clearPinSlot: Boolean = false,
        enableDeviceAuth: Boolean = false
    ): Boolean = secureStore.configureLockSlots(lockEnabled, appPin, clearPinSlot, enableDeviceAuth)

    fun lockVaultSession() {
        secureStore.lockSession()
    }

    fun createReplayPersistence(isEphemeralMode: () -> Boolean): ReplayPersistence =
        object : ReplayPersistence {
            override fun load(): PersistedReplayState {
                if (isEphemeralMode()) return PersistedReplayState()
                val raw = secureStore.loadReplayState() ?: return PersistedReplayState()
                return ReplayStateCodec.decode(raw, System.currentTimeMillis())
            }

            override fun save(state: PersistedReplayState) {
                if (isEphemeralMode()) return
                val json = ReplayStateCodec.encode(state, System.currentTimeMillis())
                runCatching { secureStore.saveReplayState(json) }
            }

            override fun wipe() {
                secureStore.wipeReplayState()
            }
        }

    fun createPinLockoutStore(): PinLockoutStore = object : PinLockoutStore {
        override fun load(): PinLockoutState {
            val raw = secureStore.loadPinLockout() ?: return PinLockoutState()
            return runCatching {
                val obj = JSONObject(raw)
                PinLockoutState(
                    failedPinAttempts = obj.optInt("failed", 0),
                    silentPeekAttempts = obj.optInt("silent", 0),
                    lockedOutUntilMs = obj.optLong("until", 0L),
                    lastAttemptWallMs = obj.optLong("last", 0L)
                )
            }.getOrDefault(PinLockoutState())
        }

        override fun save(state: PinLockoutState) {
            val json = JSONObject()
                .put("failed", state.failedPinAttempts)
                .put("silent", state.silentPeekAttempts)
                .put("until", state.lockedOutUntilMs)
                .put("last", state.lastAttemptWallMs)
                .toString()
            runCatching { secureStore.savePinLockout(json) }
        }

        override fun clear() {
            secureStore.wipePinLockout()
        }
    }

    suspend fun saveIdentity(identity: StoredIdentity, ephemeralMode: Boolean) {
        if (ephemeralMode) return
        withContext(persistDispatcher) {
            saveIdentitySync(identity, ephemeralMode)
        }
    }

    fun saveIdentitySync(identity: StoredIdentity, ephemeralMode: Boolean) {
        if (ephemeralMode) return
        try {
            persistExecutor.submit {
                secureStore.save(identity)
            }.get(1_500L, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            Log.e(TAG, "Identity save failed, attempting direct fallback", e)
            runCatching { secureStore.save(identity) }
        }
    }

    fun saveRelayAndAliasPrefs(relayUrl: String, alias: String, ephemeralMode: Boolean, markOnboarded: Boolean = false) {
        val editor = prefs.edit()
        if (ephemeralMode) {
            editor.remove("relay_url").remove("user_alias")
        } else {
            editor.putString("relay_url", relayUrl).putString("user_alias", alias)
        }
        if (markOnboarded) {
            editor.putBoolean("has_completed_onboarding", true)
        }
        editor.commit()
    }

    fun saveNetworkConfigPrefs(
        relayUrl: String,
        alias: String,
        useTor: Boolean,
        keepAlive: Boolean,
        ephemeralMode: Boolean,
        lockEnabled: Boolean
    ) {
        val editor = prefs.edit()
            .putBoolean("use_tor", useTor)
            .putBoolean("keep_alive", keepAlive)
            .putBoolean("ephemeral_mode", ephemeralMode)
            .putBoolean("lock_enabled", lockEnabled)
        if (ephemeralMode) {
            editor.remove("relay_url")
                .remove("backup_relay_url")
                .remove("user_alias")
                .remove("app_pin_hash")
                .remove("duress_pin_hash")
                .remove("pin_salt_hex")
                .remove("chat_folders_json")
                .remove("last_unlock_method")
                .remove("quick_reactions_json")
                .remove("saved_messages_enabled")
                .remove("avatar_privacy_mode")
                .remove("avatar_privacy_drop_ids")
            clearOutgoingSeqs()
            secureStore.wipeReplayState()
            secureStore.wipePinLockout()
        } else {
            editor.putString("relay_url", relayUrl)
                .putString("user_alias", alias)
                .putBoolean("has_completed_onboarding", true)
        }
        editor.commit()
    }

    fun saveBackupRelayPref(backupRelayUrl: String, ephemeralMode: Boolean) {
        val editor = prefs.edit()
        if (ephemeralMode || backupRelayUrl.isBlank()) {
            editor.remove("backup_relay_url")
        } else {
            editor.putString("backup_relay_url", backupRelayUrl)
        }
        editor.apply()
    }

    fun saveSplitRoutingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("split_routing_enabled", enabled).apply()
    }

    fun saveE2eeReceiptsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("e2ee_receipts_enabled", enabled).apply()
    }

    private fun ensureSeqLoadedLocked(ephemeralMode: Boolean) {
        if (seqLoaded) return
        if (ephemeralMode) {
            seqLoaded = true
            runCatching { appContext.getSharedPreferences(LEGACY_SEQ_PREFS, Context.MODE_PRIVATE).edit().clear().commit() }
            runCatching { appContext.deleteSharedPreferences(LEGACY_SEQ_PREFS) }
            secureStore.wipeSeqs()
            return
        }
        val persisted = runCatching { secureStore.loadOutgoingSeqs() }.getOrDefault(emptyMap())
        seqMap.putAll(persisted)

        var migratedLegacy = false
        val legacyPrefs = runCatching { appContext.getSharedPreferences(LEGACY_SEQ_PREFS, Context.MODE_PRIVATE) }.getOrNull()
        if (legacyPrefs != null) {
            val all = runCatching { legacyPrefs.all }.getOrDefault(emptyMap())
            for ((scope, rawVal) in all) {
                val seqVal = (rawVal as? Number)?.toLong() ?: continue
                if (scope.isNotBlank() && seqVal in 1L..MAX_SAFE_SEQ) {
                    val cur = seqMap[scope] ?: 0L
                    if (seqVal > cur) {
                        seqMap[scope] = seqVal
                        migratedLegacy = true
                    }
                }
            }
            if (all.isNotEmpty()) {
                runCatching { legacyPrefs.edit().clear().commit() }
            }
            runCatching { appContext.deleteSharedPreferences(LEGACY_SEQ_PREFS) }
        }
        if (migratedLegacy) {
            runCatching { secureStore.saveOutgoingSeqs(HashMap(seqMap)) }
        }
        seqLoaded = true
    }

    @Synchronized
    fun nextOutgoingSeq(scopeId: String, ephemeralMode: Boolean): Long {
        ensureSeqLoadedLocked(ephemeralMode)
        val cleanScope = scopeId.ifBlank { "global" }
        val current = seqMap[cleanScope] ?: 0L
        val next = if (current >= MAX_SAFE_SEQ) MAX_SAFE_SEQ else (current + 1L).coerceAtLeast(1L)
        seqMap[cleanScope] = next
        if (!ephemeralMode) {
            runCatching { secureStore.saveOutgoingSeqs(HashMap(seqMap)) }
        }
        return next
    }

    @Synchronized
    fun clearOutgoingSeqs() {
        seqMap.clear()
        seqLoaded = false
        secureStore.wipeSeqs()
        runCatching { appContext.getSharedPreferences(LEGACY_SEQ_PREFS, Context.MODE_PRIVATE).edit().clear().commit() }
        runCatching { appContext.deleteSharedPreferences(LEGACY_SEQ_PREFS) }
    }

    fun saveOrbotPort(port: Int) {
        prefs.edit().putInt("orbot_socks_port", port).apply()
    }

    fun saveLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("lock_enabled", enabled).commit()
    }

    fun saveOfflineMeshPrefs(bleEnabled: Boolean, wifiDirectEnabled: Boolean) {
        prefs.edit()
            .putBoolean("offline_ble_mesh_enabled", bleEnabled)
            .putBoolean("offline_wifi_direct_enabled", wifiDirectEnabled)
            .commit()
    }

    fun saveUiPreferences(languageCode: String, themeMode: String) {
        prefs.edit()
            .putString("ui_language", languageCode)
            .putString("ui_theme_mode", themeMode)
            .apply()
    }

    fun saveAllowContactRequests(allowed: Boolean) {
        prefs.edit().putBoolean("allow_contact_requests", allowed).apply()
    }

    fun saveAllowUnverifiedMessages(allowed: Boolean) {
        prefs.edit().putBoolean("allow_unverified_messages", allowed).apply()
    }

    fun saveScrambleKeypad(enabled: Boolean) {
        prefs.edit().putBoolean("scramble_keypad", enabled).apply()
    }

    fun saveBiometricUnlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("biometric_unlock_enabled", enabled).apply()
    }

    fun savePersistScheduledMessages(enabled: Boolean) {
        prefs.edit().putBoolean("persist_scheduled_messages", enabled).commit()
        if (!enabled) {
            secureStore.wipeScheduledMessages()
        }
    }

    fun saveScheduledQueue(items: List<ScheduledMessage>, ephemeralMode: Boolean, persistEnabled: Boolean) {
        if (ephemeralMode || !persistEnabled || items.isEmpty()) {
            secureStore.wipeScheduledMessages()
        } else {
            runCatching { secureStore.saveScheduledMessages(items) }
        }
    }

    fun loadScheduledQueue(ephemeralMode: Boolean, persistEnabled: Boolean): List<ScheduledMessage> {
        if (ephemeralMode || !persistEnabled) return emptyList()
        return runCatching { secureStore.loadScheduledMessages() }.getOrDefault(emptyList())
    }

    fun wipeScheduledQueue() {
        secureStore.wipeScheduledMessages()
    }

    fun saveAvatarPrivacy(config: AvatarPrivacyConfig, ephemeralMode: Boolean) {
        val editor = prefs.edit()
            .remove("avatar_privacy_drop_ids")
        if (ephemeralMode) {
            editor.remove("avatar_privacy_mode")
        } else {
            // Mode & dropId allow/block list are encrypted inside SecureStore StoredIdentity; avoid plaintext Drop-IDs on disk.
            editor.putString("avatar_privacy_mode", config.mode.code)
        }
        editor.apply()
    }

    fun scrubLegacyAvatarPrivacyDropIds() {
        if (prefs.contains("avatar_privacy_drop_ids")) {
            prefs.edit().remove("avatar_privacy_drop_ids").apply()
        }
    }

    fun saveQuickReactions(emojis: List<String>, ephemeralMode: Boolean) {
        val editor = prefs.edit()
        if (ephemeralMode) {
            editor.remove("quick_reactions_json")
        } else {
            editor.putString("quick_reactions_json", QuickReactionsCodec.encode(emojis))
        }
        editor.apply()
    }

    fun saveChatFolders(folders: List<ChatFolder>, ephemeralMode: Boolean) {
        val editor = prefs.edit()
        if (ephemeralMode || folders.isEmpty()) {
            editor.remove("chat_folders_json")
        } else {
            editor.putString("chat_folders_json", ChatFolderCodec.encode(folders))
        }
        editor.apply()
    }

    fun saveTypographyPreferences(fontScaleCode: String, useSystemFont: Boolean) {
        prefs.edit()
            .putString("ui_font_scale", fontScaleCode)
            .putBoolean("ui_use_system_font", useSystemFont)
            .apply()
    }

    fun saveLastUnlockMethod(method: LastUnlockMethod, ephemeralMode: Boolean) {
        val editor = prefs.edit()
        if (ephemeralMode) {
            editor.remove("last_unlock_method")
        } else {
            editor.putString("last_unlock_method", method.code)
        }
        editor.apply()
    }

    fun saveSavedMessagesEnabled(enabled: Boolean, ephemeralMode: Boolean) {
        val editor = prefs.edit()
        if (ephemeralMode) {
            editor.remove("saved_messages_enabled")
        } else {
            editor.putBoolean("saved_messages_enabled", enabled)
        }
        editor.apply()
    }

    fun saveOnboardingCompletion(
        alias: String,
        ephemeralMode: Boolean,
        lockEnabled: Boolean,
        appPinHash: String?,
        duressPinHash: String?,
        pinSaltHex: String?
    ) {
        val editor = prefs.edit()
            .putBoolean("ephemeral_mode", ephemeralMode)
            .putBoolean("has_completed_onboarding", true)
            .putBoolean("lock_enabled", lockEnabled)
            .remove("app_pin_hash")
            .remove("duress_pin_hash")
            .remove("pin_salt_hex")
        if (ephemeralMode) {
            // Zero disk footprint in ephemeral mode: never write alias, PINs, or seqs to disk
            clearOutgoingSeqs()
            secureStore.wipeReplayState()
            secureStore.wipePinLockout()
            editor.remove("user_alias")
                .remove("relay_url")
                .remove("backup_relay_url")
                .remove("chat_folders_json")
                .remove("last_unlock_method")
                .remove("quick_reactions_json")
                .remove("saved_messages_enabled")
                .remove("avatar_privacy_mode")
                .remove("avatar_privacy_drop_ids")
        } else {
            editor.putString("user_alias", alias)
        }
        editor.commit()
    }

    fun savePinsToPrefs(appPinHash: String?, duressPinHash: String?, pinSaltHex: String?, lockEnabled: Boolean, ephemeralMode: Boolean) {
        if (ephemeralMode) return
        prefs.edit()
            .putBoolean("lock_enabled", lockEnabled)
            .remove("app_pin_hash")
            .remove("duress_pin_hash")
            .remove("pin_salt_hex")
            .commit()
    }

    fun scrubLegacyPinPrefs() {
        if (prefs.contains("app_pin_hash") || prefs.contains("duress_pin_hash") || prefs.contains("pin_salt_hex")) {
            prefs.edit()
                .remove("app_pin_hash")
                .remove("duress_pin_hash")
                .remove("pin_salt_hex")
                .apply()
        }
    }

    fun ensurePinSalt(existingSaltHex: String?): String {
        if (!existingSaltHex.isNullOrBlank()) return existingSaltHex
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return GhostKeyUtils.bytesToHex(bytes)
    }

    fun hashPin(pin: String, saltHex: String?): String {
        val normalized = pin.trim()
        val salt = if (!saltHex.isNullOrBlank()) {
            saltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        } else {
            LEGACY_PIN_SALT.toByteArray(Charsets.UTF_8)
        }
        val chars = normalized.toCharArray()
        val hash = try {
            GhostKeyUtils.pbkdf2HmacSha256(chars, salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS / 8)
        } finally {
            chars.fill('\u0000')
        }
        return GhostKeyUtils.bytesToHex(hash).also { hash.fill(0) }
    }

    fun verifyPinConstantTime(pin: String, expectedHashHex: String?, saltHex: String?): Boolean {
        if (expectedHashHex.isNullOrBlank()) return false
        val computed = hashPin(pin, saltHex)
        return MessageDigest.isEqual(
            computed.toByteArray(Charsets.US_ASCII),
            expectedHashHex.toByteArray(Charsets.US_ASCII)
        )
    }

    suspend fun wipeStorageOnly() {
        clearOutgoingSeqs()
        secureStore.wipeScheduledMessages()
        secureStore.wipeReplayState()
        secureStore.wipePinLockout()
        prefs.edit()
            .remove("persist_scheduled_messages")
            .remove("avatar_privacy_mode")
            .remove("avatar_privacy_drop_ids")
            .remove("chat_folders_json")
            .remove("last_unlock_method")
            .remove("quick_reactions_json")
            .remove("saved_messages_enabled")
            .commit()
        withContext(persistDispatcher) {
            secureStore.wipe()
        }
    }

    fun wipeAllSync() {
        try {
            persistExecutor.shutdownNow()
            persistExecutor.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Exception) {}
        try { persistDispatcher.close() } catch (_: Exception) {}
        clearOutgoingSeqs()
        StandalonePgpEngine.clearCache()
        AudioRecorderManager.purgeOrphanedCacheFiles(appContext)
        shredPdfCacheDirectory(appContext)
        com.ghostkey.app.ui.components.shredAvatarCacheDirectory(appContext)
        secureStore.wipe()
        prefs.edit().clear().commit()
        runCatching { appContext.deleteSharedPreferences("ghostkey_prefs") }
        runCatching { appContext.deleteSharedPreferences("ghostkey_seq_prefs") }
        runCatching { appContext.deleteSharedPreferences("ghostkey_ui_hints") }
    }

    suspend fun generateFreshIdentity(alias: String?): PgpKeyPairArmored =
        withContext(Dispatchers.Default) {
            StandalonePgpEngine.generateKeyPair(alias)
        }

    fun exportEncryptedBackup(identity: StoredIdentity, passphrase: String): String =
        secureStore.exportEncryptedBackup(identity, passphrase)

    fun importEncryptedBackup(backupJson: String, passphrase: String): StoredIdentity =
        secureStore.importEncryptedBackup(backupJson, passphrase)
}
