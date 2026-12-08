package com.ghostkey.relay.ui

import java.net.URLEncoder

/**
 * Generates canonical `ghostkey://relay?...` and `https://www.owly.software/#relay=...` links
 * matching `:app`'s `RelayImportParser` 100%.
 */
object RelayDeepLink {

    const val DEFAULT_RELAY_NAME = "Ghost Relay"

    fun buildGhostKeyDeepLink(
        relayUrl: String,
        label: String = DEFAULT_RELAY_NAME
    ): String {
        val cleanUrl = relayUrl.trim().trimEnd('/')
        val cleanLabel = label.trim().ifEmpty { DEFAULT_RELAY_NAME }
        return "ghostkey://relay?url=${encodeParam(cleanUrl)}&name=${encodeParam(cleanLabel)}"
    }

    fun buildOwlyUniversalLink(
        relayUrl: String,
        label: String = DEFAULT_RELAY_NAME
    ): String {
        val cleanUrl = relayUrl.trim().trimEnd('/')
        val cleanLabel = label.trim().ifEmpty { DEFAULT_RELAY_NAME }
        return "https://www.owly.software/#relay=${encodeParam(cleanUrl)}&name=${encodeParam(cleanLabel)}"
    }

    private fun encodeParam(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
