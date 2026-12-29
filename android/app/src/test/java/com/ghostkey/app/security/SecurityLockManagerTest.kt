package com.ghostkey.app.security

import org.junit.Assert.*
import org.junit.Test

class SecurityLockManagerTest {

    private class InMemoryLockoutStore : PinLockoutStore {
        var state: PinLockoutState = PinLockoutState()
        var clearCount: Int = 0

        override fun load(): PinLockoutState = state
        override fun save(state: PinLockoutState) { this.state = state }
        override fun clear() {
            clearCount++
            state = PinLockoutState()
        }
    }

    private fun newManager(
        store: PinLockoutStore,
        clock: () -> Long,
        expectedPin: String = "135790"
    ): SecurityLockManager = SecurityLockManager(
        context = null,
        pinVerifier = { pin, expected, _ -> expected != null && pin == expected },
        pinHasher = { pin, _ -> pin },
        pinSaltProvider = { it ?: "salt" },
        savePinsCallback = { _, _, _, _, _ -> },
        wipeAllCallback = {},
        nowMs = clock,
        lockoutStore = store
    ).apply {
        loadFromPrefs(expectedPin, null, "salt")
    }

    @Test
    fun failedAttemptsAndLockout_persistAcrossRestart() {
        var now = 1_000_000L
        val store = InMemoryLockoutStore()
        val firstSession = newManager(store, { now })

        // 4 failures: not locked yet
        repeat(4) {
            assertFalse(firstSession.verifyPin("000000"))
        }
        assertFalse(firstSession.isLockedOut)
        assertEquals(4, store.state.failedPinAttempts)

        // 5th failure triggers 5s lockout persisted to disk
        assertFalse(firstSession.verifyPin("000000"))
        assertTrue(firstSession.isLockedOut)
        assertEquals(5_000L, firstSession.lockedOutUntilMs - now)

        // Simulate app restart (brand new SecurityLockManager reading same store)
        val restarted = newManager(store, { now + 2_000L })
        assertEquals(5, restarted.failedPinAttempts)
        assertTrue(restarted.isLockedOut)
        assertFalse("Correct PIN must be refused during active lockout", restarted.verifyPin("135790"))
        assertEquals(3L, restarted.remainingLockoutSeconds())

        // After lockout expires, correct PIN succeeds and clears persisted lockout state
        now += 6_000L
        assertTrue(restarted.verifyPin("135790"))
        assertEquals(0, restarted.failedPinAttempts)
        assertEquals(0, store.state.failedPinAttempts)
        assertEquals(0L, store.state.lockedOutUntilMs)
        assertTrue(store.clearCount >= 1)
    }

    @Test
    fun clockRollback_doesNotBypassOrShortenLockout() {
        var now = 5_000_000L
        val store = InMemoryLockoutStore()
        val mgr = newManager(store, { now })
        repeat(5) { mgr.verifyPin("999999") }
        assertEquals(5_000L, mgr.lockedOutUntilMs - now)

        // Attacker rolls system clock backwards by 1 hour
        now -= 3_600_000L
        val restarted = newManager(store, { now })
        assertTrue(restarted.isLockedOut)
        assertEquals(5L, restarted.remainingLockoutSeconds())
    }
}
