package com.ghostkey.relay.ui

import com.ghostkey.relay.tor.OrbotLoopbackBridgeBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayStringsTest {

    @Test
    fun englishAndArabicStrings_allFieldsNonBlankAndDirectionCorrect() {
        assertFalse(RelayStringsEn.isRtl)
        assertTrue(RelayStringsAr.isRtl)
        assertEquals(RelayStringsEn, relayStringsFor("en"))
        assertEquals(RelayStringsAr, relayStringsFor("ar"))
        assertEquals(RelayStringsAr, relayStringsFor("AR"))
        assertEquals(RelayStringsEn, relayStringsFor("fr"))

        for (bundle in listOf(RelayStringsEn, RelayStringsAr)) {
            assertTrue(bundle.appTitle.isNotBlank())
            assertTrue(bundle.appSubtitle.isNotBlank())
            assertTrue(bundle.modeSpareDevice.isNotBlank())
            assertTrue(bundle.modeSameDevice.isNotBlank())
            assertTrue(bundle.dozeWarningTitle.isNotBlank())
            assertTrue(bundle.dozeWarningBody.isNotBlank())
            assertTrue(bundle.batteryOptimizeButton.isNotBlank())
            assertTrue(bundle.backendArti.isNotBlank())
            assertTrue(bundle.backendOrbot.isNotBlank())
            assertTrue(bundle.backendLoopback.isNotBlank())
            assertTrue(bundle.startRelayButton.isNotBlank())
            assertTrue(bundle.stopRelayButton.isNotBlank())
            assertTrue(bundle.actionCopy.isNotBlank())
            assertTrue(bundle.actionSendToGhostKey.isNotBlank())
            assertTrue(bundle.actionShare.isNotBlank())
            assertTrue(bundle.telemetrySectionTitle.isNotBlank())
            assertTrue(bundle.zeroInspectionBadgeTitle.isNotBlank())
            assertTrue(bundle.zeroInspectionBadgeBody.isNotBlank())
            assertTrue(bundle.uiModeSimple.isNotBlank())
            assertTrue(bundle.uiModePro.isNotBlank())
            assertTrue(bundle.batteryGateTitle.isNotBlank())
            assertTrue(bundle.batteryGateBody.isNotBlank())
            assertTrue(bundle.batteryGateAllowButton.isNotBlank())
            assertTrue(bundle.scheduleButton.isNotBlank())
            assertTrue(bundle.scheduleDialogTitle.isNotBlank())
            assertTrue(bundle.scheduleSaveButton.isNotBlank())
            assertTrue(bundle.scheduleCancelButton.isNotBlank())
            assertEquals(7, bundle.scheduleDayShortLabels.size)
            assertTrue(bundle.scheduleDayShortLabels.all { it.isNotBlank() })
            assertTrue(bundle.webUiSectionTitle.isNotBlank())
            assertTrue(bundle.webUiToggleLabel.isNotBlank())
            assertTrue(bundle.webUiToggleDesc.isNotBlank())
            assertTrue(bundle.webUiStopToChangeHint.isNotBlank())
            assertTrue(bundle.webUiLiveHint.isNotBlank())
        }
    }

    @Test
    fun deepLinkAndUniversalLink_matchGhostKeyRelayImportParserFormat() {
        val onionHost = "a".repeat(56) + ".onion"
        val onionUrl = "http://$onionHost"

        val deepLink = RelayDeepLink.buildGhostKeyDeepLink(onionUrl)
        assertEquals(
            "ghostkey://relay?url=http%3A%2F%2F${onionHost}&name=Ghost%20Relay",
            deepLink
        )

        val universal = RelayDeepLink.buildOwlyUniversalLink(onionUrl)
        assertEquals(
            "https://www.owly.software/#relay=http%3A%2F%2F${onionHost}&name=Ghost%20Relay",
            universal
        )

        val loopbackLink = RelayDeepLink.buildGhostKeyDeepLink("http://127.0.0.1:8765/")
        assertEquals(
            "ghostkey://relay?url=http%3A%2F%2F127.0.0.1%3A8765&name=Ghost%20Relay",
            loopbackLink
        )
    }

    @Test
    fun orbotV3OnionValidation_acceptsStrict56CharBase32Only() {
        val valid = "a234567".repeat(8) + ".onion"
        assertEquals(valid, OrbotLoopbackBridgeBackend.normalizeV3OnionHost(valid))
        assertEquals(valid, OrbotLoopbackBridgeBackend.normalizeV3OnionHost("HTTP://${valid.uppercase()}/"))
        assertEquals(valid, OrbotLoopbackBridgeBackend.normalizeV3OnionHost("http://$valid:80/"))

        assertNull(OrbotLoopbackBridgeBackend.normalizeV3OnionHost(""))
        assertNull(OrbotLoopbackBridgeBackend.normalizeV3OnionHost("short.onion"))
        assertNull(OrbotLoopbackBridgeBackend.normalizeV3OnionHost("0".repeat(56) + ".onion")) // '0' not base32
        assertNull(OrbotLoopbackBridgeBackend.normalizeV3OnionHost("https://example.com"))
    }
}
