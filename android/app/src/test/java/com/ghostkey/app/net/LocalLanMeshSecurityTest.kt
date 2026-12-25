package com.ghostkey.app.net

import com.ghostkey.app.crypto.StandalonePgpEngine
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.Socket

class LocalLanMeshSecurityTest {

    private fun sendTcpLine(port: Int, line: String): String? {
        Socket(InetAddress.getLoopbackAddress(), port).use { sock ->
            sock.soTimeout = 3000
            val writer = PrintWriter(sock.getOutputStream(), true)
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            writer.println(line)
            return reader.readLine()
        }
    }

    @Test
    fun directMesh_rejectsUnverifiedPeersAndAcceptsVerifiedPeerWithBoundSenderId() {
        val received = mutableListOf<Pair<String, String>>()
        val alice = StandalonePgpEngine.generateKeyPair("Alice")
        val bob = StandalonePgpEngine.generateKeyPair("Bob")
        val mesh = LocalLanMesh(
            context = null,
            onDirectMessageReceived = { sender, ct -> received.add(sender to ct) },
            listenPort = 0
        )
        mesh.setIdentityAuth(
            signer = { ch -> StandalonePgpEngine.signChallenge(ch, bob.privateKeyArmored) },
            verifier = { claimed, ch, proof ->
                claimed == alice.dropId && StandalonePgpEngine.verifyChallenge(ch, proof, alice.publicKeyArmored)
            }
        )
        mesh.start(bob.dropId)
        try {
            val deadline = System.currentTimeMillis() + 3000L
            while (mesh.boundTcpPort() == 0 && System.currentTimeMillis() < deadline) {
                Thread.sleep(20)
            }
            val port = mesh.boundTcpPort()
            assertTrue("Expected bound ephemeral TCP port", port > 0)

            // Unverified peer MUST be rejected on direct_mesh
            val spoofEnvelope = JSONObject()
                .put("type", "direct_mesh")
                .put("senderDropId", alice.dropId)
                .put("ciphertext", "spam-ciphertext")
                .toString()
            assertEquals("REJECT", sendTcpLine(port, spoofEnvelope))
            assertTrue(received.isEmpty())

            // Mutual PGP challenge exchange authenticates Alice
            val challenge = "nonce-12345"
            val exchange = JSONObject()
                .put("type", "mesh_id_exchange")
                .put("dropId", alice.dropId)
                .put("port", port)
                .put("challenge", challenge)
                .put("proof", StandalonePgpEngine.signChallenge(challenge, alice.privateKeyArmored))
                .toString()
            val ackJson = JSONObject(sendTcpLine(port, exchange)!!)
            assertEquals("mesh_id_exchange_ack", ackJson.getString("type"))
            assertTrue(StandalonePgpEngine.verifyChallenge(challenge, ackJson.getString("proof"), bob.publicKeyArmored))

            // Verified peer can send; server binds senderDropId to authenticated peer (ignores spoofed field)
            val msgEnvelope = JSONObject()
                .put("type", "direct_mesh")
                .put("senderDropId", "forged-sender-id")
                .put("ciphertext", "real-ciphertext")
                .toString()
            assertEquals("ACK", sendTcpLine(port, msgEnvelope))
            Thread.sleep(50)
            assertEquals(1, received.size)
            assertEquals(alice.dropId, received[0].first)
            assertEquals("real-ciphertext", received[0].second)
        } finally {
            mesh.stop()
        }
    }

    @Test
    fun directMsgRateLimit_capsExcessiveTrafficPerIp() {
        val mesh = LocalLanMesh(context = null, onDirectMessageReceived = { _, _ -> })
        val now = 10_000L
        repeat(60) {
            assertTrue(mesh.isDirectMsgAllowed("192.168.1.50", now))
        }
        assertFalse("61st message in same minute must be rejected", mesh.isDirectMsgAllowed("192.168.1.50", now))
        assertTrue("Other IP unaffected", mesh.isDirectMsgAllowed("192.168.1.51", now))
        assertTrue("Resets after 60s window", mesh.isDirectMsgAllowed("192.168.1.50", now + 60_001L))
    }
}
