package com.ghostkey.app.security

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.os.SystemClock
import com.ghostkey.app.data.IdentityRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class PinLockoutState(
    val failedPinAttempts: Int = 0,
    val silentPeekAttempts: Int = 0,
    val lockedOutUntilMs: Long = 0L,
    val lastAttemptWallMs: Long = 0L
)

internal interface PinLockoutStore {
    fun load(): PinLockoutState
    fun save(state: PinLockoutState)
    fun clear()
}

/**
 * Coordinates App Lock, PIN / Duress PIN verification, persistent lockout backoff,
 * Clipboard auto-clear, and Panic Wipe.
 */
internal class SecurityLockManager(
    private val context: Context?,
    private val pinVerifier: (pin: String, expectedHash: String?, saltHex: String?) -> Boolean,
    private val pinHasher: (pin: String, saltHex: String?) -> String,
    private val pinSaltProvider: (existingSaltHex: String?) -> String,
    private val savePinsCallback: (String?, String?, String?, Boolean, Boolean) -> Unit,
    private val wipeAllCallback: () -> Unit,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val lockoutStore: PinLockoutStore? = null,
    private val isEphemeralMode: () -> Boolean = { false }
) {
    constructor(
        context: Context,
        identityRepo: IdentityRepository,
        nowMs: () -> Long = { SystemClock.elapsedRealtime() },
        lockoutStore: PinLockoutStore? = null,
        isEphemeralMode: () -> Boolean = { false }
    ) : this(
        context = context,
        pinVerifier = identityRepo::verifyPinConstantTime,
        pinHasher = identityRepo::hashPin,
        pinSaltProvider = identityRepo::ensurePinSalt,
        savePinsCallback = identityRepo::savePinsToPrefs,
        wipeAllCallback = identityRepo::wipeAllSync,
        nowMs = nowMs,
        lockoutStore = lockoutStore,
        isEphemeralMode = isEphemeralMode
    )

    var appPinHash: String? = null
    var duressPinHash: String? = null
    var pinSaltHex: String? = null

    companion object {
        private const val MAX_SILENT_PEEK_ATTEMPTS = 4
        private const val MAX_LOCKOUT_MS = 300_000L

        fun copySensitiveToClipboard(
            context: Context?,
            label: String,
            value: String,
            scope: CoroutineScope
        ) {
            val clipboard = context?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            val clip = ClipData.newPlainText(label, value).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    description.extras = PersistableBundle().apply {
                        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                    }
                }
            }
            clipboard.setPrimaryClip(clip)
            scope.launch {
                delay(45_000L)
                runCatching {
                    if (clipboard.hasPrimaryClip() && clipboard.primaryClip?.getItemAt(0)?.text?.toString() == value) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            clipboard.clearPrimaryClip()
                        } else {
                            clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                        }
                    }
                }
            }
        }
    }

    var failedPinAttempts: Int = 0
        private set
    var silentPeekAttempts: Int = 0
        private set
    var lockedOutUntilMs: Long = 0L
        private set
    private var lastAttemptWallMs: Long = 0L

    init {
        reloadLockoutState()
    }

    val hasAppPin: Boolean get() = !appPinHash.isNullOrBlank()
    val hasDuressPin: Boolean get() = !duressPinHash.isNullOrBlank()
    val isLockedOut: Boolean @Synchronized get() {
        enforceClockRollbackGuard(nowMs())
        return nowMs() < lockedOutUntilMs
    }

    @Synchronized
    fun reloadLockoutState() {
        val loaded = lockoutStore?.load() ?: return
        failedPinAttempts = loaded.failedPinAttempts.coerceAtLeast(0)
        silentPeekAttempts = loaded.silentPeekAttempts.coerceAtLeast(0)
        lockedOutUntilMs = loaded.lockedOutUntilMs.coerceAtLeast(0L)
        lastAttemptWallMs = loaded.lastAttemptWallMs.coerceAtLeast(0L)
        enforceClockRollbackGuard(nowMs())
    }

    private fun persistLockoutState() {
        if (isEphemeralMode()) return
        lockoutStore?.save(
            PinLockoutState(
                failedPinAttempts = failedPinAttempts,
                silentPeekAttempts = silentPeekAttempts,
                lockedOutUntilMs = lockedOutUntilMs,
                lastAttemptWallMs = lastAttemptWallMs
            )
        )
    }

    private fun enforceClockRollbackGuard(now: Long) {
        if (lockedOutUntilMs > 0L && lastAttemptWallMs > 0L && now < lastAttemptWallMs) {
            val remaining = (lockedOutUntilMs - lastAttemptWallMs).coerceIn(0L, MAX_LOCKOUT_MS)
            lockedOutUntilMs = now + remaining
            lastAttemptWallMs = now
            persistLockoutState()
        }
    }

    @Synchronized
    fun remainingLockoutSeconds(): Long {
        val now = nowMs()
        enforceClockRollbackGuard(now)
        val rem = lockedOutUntilMs - now
        return if (rem <= 0L) 0L else (rem + 999L) / 1000L
    }

    @Synchronized
    fun loadFromPrefs(prefsAppPin: String?, prefsDuressPin: String?, prefsSalt: String?) {
        appPinHash = prefsAppPin
        duressPinHash = prefsDuressPin
        pinSaltHex = prefsSalt
    }

    @Synchronized
    fun mergeFromStoredIdentity(storedAppPin: String?, storedDuressPin: String?, storedSalt: String?) {
        if (!storedSalt.isNullOrBlank()) pinSaltHex = storedSalt
        if (!storedAppPin.isNullOrBlank()) appPinHash = storedAppPin
        if (!storedDuressPin.isNullOrBlank()) duressPinHash = storedDuressPin
    }

    @Synchronized
    fun replaceFromStoredIdentity(storedAppPin: String?, storedDuressPin: String?, storedSalt: String?) {
        pinSaltHex = storedSalt?.takeIf { it.isNotBlank() }
        appPinHash = storedAppPin?.takeIf { it.isNotBlank() }
        duressPinHash = storedDuressPin?.takeIf { it.isNotBlank() }
    }

    fun configureOnboardingPins(
        appPin: String?,
        duressPin: String?,
        ephemeralMode: Boolean
    ): Triple<String?, String?, String?> {
        val newSalt = if (!ephemeralMode && (!appPin.isNullOrBlank() || !duressPin.isNullOrBlank())) {
            pinSaltProvider(pinSaltHex)
        } else null
        val newAppHash = if (!appPin.isNullOrBlank()) pinHasher(appPin, newSalt) else null
        val newDuressHash = if (!duressPin.isNullOrBlank()) pinHasher(duressPin, newSalt) else null
        pinSaltHex = newSalt
        appPinHash = newAppHash
        duressPinHash = newDuressHash
        return Triple(newAppHash, newDuressHash, newSalt)
    }

    fun setAppPin(pin: String?, ephemeralMode: Boolean): Boolean {
        if (pin != null && !duressPinHash.isNullOrBlank() &&
            pinVerifier(pin, duressPinHash, pinSaltHex)
        ) {
            throw IllegalArgumentException("App PIN cannot match Duress PIN")
        }
        val salt = if (pin != null) pinSaltProvider(pinSaltHex) else pinSaltHex
        val hash = if (pin != null) pinHasher(pin, salt) else null
        pinSaltHex = salt
        appPinHash = hash
        val newLockEnabled = hash != null
        if (hash == null) {
            failedPinAttempts = 0
            silentPeekAttempts = 0
            lockedOutUntilMs = 0L
            lastAttemptWallMs = 0L
            lockoutStore?.clear()
        }
        savePinsCallback(hash, duressPinHash, salt, newLockEnabled, ephemeralMode)
        return newLockEnabled
    }

    fun setDuressPin(pin: String?, lockEnabled: Boolean, ephemeralMode: Boolean) {
        if (pin != null && !appPinHash.isNullOrBlank() &&
            pinVerifier(pin, appPinHash, pinSaltHex)
        ) {
            throw IllegalArgumentException("Duress PIN cannot match App PIN")
        }
        val salt = if (pin != null) pinSaltProvider(pinSaltHex) else pinSaltHex
        val hash = if (pin != null) pinHasher(pin, salt) else null
        pinSaltHex = salt
        duressPinHash = hash
        savePinsCallback(appPinHash, hash, salt, lockEnabled, ephemeralMode)
    }

    @Synchronized
    fun verifyPin(pin: String, recordFailure: Boolean = true): Boolean {
        val now = nowMs()
        enforceClockRollbackGuard(now)
        if (now < lockedOutUntilMs) {
            return false
        }
        if (appPinHash.isNullOrBlank()) {
            return false
        }
        if (!recordFailure && silentPeekAttempts >= MAX_SILENT_PEEK_ATTEMPTS) {
            return false
        }
        if (pinVerifier(pin, appPinHash, pinSaltHex)) {
            failedPinAttempts = 0
            silentPeekAttempts = 0
            lockedOutUntilMs = 0L
            lastAttemptWallMs = 0L
            lockoutStore?.clear()
            return true
        }
        lastAttemptWallMs = now
        if (recordFailure) {
            failedPinAttempts++
            if (failedPinAttempts >= 5) {
                val exponent = (failedPinAttempts - 5).coerceAtMost(6)
                val delayMs = (5_000L shl exponent).coerceAtMost(MAX_LOCKOUT_MS)
                lockedOutUntilMs = now + delayMs
            }
        } else {
            silentPeekAttempts++
        }
        persistLockoutState()
        return false
    }

    fun isDuressPin(pin: String): Boolean =
        !duressPinHash.isNullOrBlank() && pinVerifier(pin, duressPinHash, pinSaltHex)

    fun hasDeviceKeyguard(): Boolean =
        (context?.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true

    fun copySensitiveWithAutoClear(label: String, value: String, scope: CoroutineScope) {
        copySensitiveToClipboard(context, label, value, scope)
    }

    fun clearClipboardAndSecrets() {
        runCatching {
            val clipboard = context?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard?.clearPrimaryClip()
            } else {
                clipboard?.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
        appPinHash = null
        duressPinHash = null
        pinSaltHex = null
        failedPinAttempts = 0
        silentPeekAttempts = 0
        lockedOutUntilMs = 0L
        lastAttemptWallMs = 0L
        lockoutStore?.clear()
        wipeAllCallback()
    }
}
