package com.ghostkey.app.net

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okhttp3.MediaType
import okhttp3.ResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class TorRelayClientResponseLimitTest {

    @Test
    fun readBoundedResponseBody_allowsWithinLimitAndRejectsDeclaredOrStreamingOverflow() {
        val okBody = """{"status":"ok"}""".toResponseBody("application/json".toMediaType())
        assertEquals("""{"status":"ok"}""", TorRelayClient.readBoundedResponseBody(okBody, 64))

        // Declared Content-Length over limit fails immediately
        val bigDeclared = "a".repeat(128).toResponseBody("application/json".toMediaType())
        assertThrows(IOException::class.java) {
            TorRelayClient.readBoundedResponseBody(bigDeclared, 64)
        }

        // Unknown Content-Length (-1) streaming over limit fails without unbounded buffering
        val unknownLenBody = object : ResponseBody() {
            override fun contentType(): MediaType = "application/json".toMediaType()
            override fun contentLength(): Long = -1L
            override fun source(): BufferedSource = Buffer().writeUtf8("b".repeat(200))
        }
        assertThrows(IOException::class.java) {
            TorRelayClient.readBoundedResponseBody(unknownLenBody, 64)
        }
    }
}
