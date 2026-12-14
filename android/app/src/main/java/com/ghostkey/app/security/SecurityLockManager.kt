package com.ghostkey.app.security

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import com.ghostkey.app.data.IdentityRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Coordinates App Lock, PIN / Duress PIN verification, Clipboard auto-clear, and Panic Wipe.
 */
internal class SecurityLockManager(
    private val context: Context,
    private val identityRepo: IdentityRepository,
    private val nowMs: () -> Long = System::currentTimeMillis
) {
    var appPinHash: String? = null
    var duressPinHash: String? = null
    var pinSaltHex: String? = null

    companion object {
        private const val MAX_SILENT_PEEK_ATTEMPTS = 12
    }

    var failedPinAttempts: Int = 0
        private set
    private var silentPeekAttempts: Int = 0
    var lockedOutUntilMs: Long = 0L
        private set

    val hasAppPin: Boolean get() = !appPinHash.isNullOrBlank()
    val hasDuressPin: Boolean get() = !duressPinHash.isNullOrBlank()
    val isLockedOut: Boolean get() = nowMs() < lockedOutUntilMs

    fun remainingLockoutSeconds(): Long {
        val rem = lockedOutUntilMs - nowMs()
        return if (rem <= 0L) 0L else (rem + 999L) / 1000L
    }

    fun loadFromPrefs(prefsAppPin: String?, prefsDuressPin: String?, prefsSalt: String?) {
        appPinHash = prefsAppPin
        duressPinHash = prefsDuressPin
        pinSaltHex = prefsSalt
    }

    fun mergeFromStoredIdentity(storedAppPin: String?, storedDuressPin: String?, storedSalt: String?) {
        if (!storedSalt.isNullOrBlank()) pinSaltHex = storedSalt
        if (!storedAppPin.isNullOrBlank()) appPinHash = storedAppPin
        if (!storedDuressPin.isNullOrBlank()) duressPinHash = storedDuressPin
    }

    fun configureOnboardingPins(
        appPin: String?,
        duressPin: String?,
        ephemeralMode: Boolean
    ): Triple<String?, String?, String?> {
        val newSalt = if (!ephemeralMode && (!appPin.isNullOrBlank() || !duressPin.isNullOrBlank())) {
            identityRepo.ensurePinSalt(pinSaltHex)
        } else null
        val newAppHash = if (!appPin.isNullOrBlank()) identityRepo.hashPin(appPin, newSalt) else null
        val newDuressHash = if (!duressPin.isNullOrBlank()) identityRepo.hashPin(duressPin, newSalt) else null
        pinSaltHex = newSalt
        appPinHash = newAppHash
        duressPinHash = newDuressHash
        return Triple(newAppHash, newDuressHash, newSalt)
    }

    fun setAppPin(pin: String?, ephemeralMode: Boolean): Boolean {
        if (pin != null && !duressPinHash.isNullOrBlank() &&
            identityRepo.verifyPinConstantTime(pin, duressPinHash, pinSaltHex)
        ) {
            throw IllegalArgumentException("App PIN cannot match Duress PIN")
        }
        val salt = if (pin != null) identityRepo.ensurePinSalt(pinSaltHex) else pinSaltHex
        val hash = if (pin != null) identityRepo.hashPin(pin, salt) else null
        pinSaltHex = salt
        appPinHash = hash
        val newLockEnabled = hash != null
        identityRepo.savePinsToPrefs(hash, duressPinHash, salt, newLockEnabled, ephemeralMode)
        return newLockEnabled
    }

    fun setDuressPin(pin: String?, lockEnabled: Boolean, ephemeralMode: Boolean) {
        if (pin != null && !appPinHash.isNullOrBlank() &&
            identityRepo.verifyPinConstantTime(pin, appPinHash, pinSaltHex)
        ) {
            throw IllegalArgumentException("Duress PIN cannot match App PIN")
        }
        val salt = if (pin != null) identityRepo.ensurePinSalt(pinSaltHex) else pinSaltHex
        val hash = if (pin != null) identityRepo.hashPin(pin, salt) else null
        pinSaltHex = salt
        duressPinHash = hash
        identityRepo.savePinsToPrefs(appPinHash, hash, salt, lockEnabled, ephemeralMode)
    }

    fun verifyPin(pin: String, recordFailure: Boolean = true): Boolean {
        val now = nowMs()
        if (now < lockedOutUntilMs) {
            return false
        }
        if (appPinHash.isNullOrBlank()) {
            return false
        }
        if (!recordFailure && silentPeekAttempts >= MAX_SILENT_PEEK_ATTEMPTS) {
            return false
        }
        if (identityRepo.verifyPinConstantTime(pin, appPinHash, pinSaltHex)) {
            failedPinAttempts = 0
            silentPeekAttempts = 0
            lockedOutUntilMs = 0L
            return true
        }
        if (recordFailure) {
            failedPinAttempts++
            if (failedPinAttempts >= 5) {
                val exponent = (failedPinAttempts - 5).coerceAtMost(6)
                val delayMs = (5_000L shl exponent).coerceAtMost(300_000L)
                lockedOutUntilMs = now + delayMs
            }
        } else {
            silentPeekAttempts++
        }
        return false
    }

    fun isDuressPin(pin: String): Boolean =
        !duressPinHash.isNullOrBlank() && identityRepo.verifyPinConstantTime(pin, duressPinHash, pinSaltHex)

    fun hasDeviceKeyguard(): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true

    fun copySensitiveWithAutoClear(label: String, value: String, scope: CoroutineScope) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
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
                    clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        }
    }

    fun clearClipboardAndSecrets() {
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("", ""))
        }
        appPinHash = null
        duressPinHash = null
        pinSaltHex = null
        failedPinAttempts = 0
        silentPeekAttempts = 0
        lockedOutUntilMs = 0L
        identityRepo.wipeAllSync()
    }
}
