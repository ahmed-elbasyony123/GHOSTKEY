package com.ghostkey.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactAndGroupTest {
    @Test
    fun outgoingRequestGateDefaultsToDenyAndAcceptanceLiftsIt() {
        val pending = Contact(
            id = "peer",
            alias = "Peer",
            dropId = "peer",
            publicKeyArmored = "",
            fingerprint = "",
            outgoingRequestPending = true
        )
        assertFalse(pending.canSendDirectContent())
        assertTrue(pending.copy(remoteAllowsUnverifiedMessages = true).canSendDirectContent())
        assertTrue(pending.copy(outgoingRequestPending = false).canSendDirectContent())
        assertFalse(
            pending.copy(remoteAllowsUnverifiedMessages = true, outgoingRequestPending = true)
                .copy(remoteAllowsUnverifiedMessages = false)
                .canSendDirectContent()
        )
    }
}
