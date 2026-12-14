package com.ghostkey.app.ui.strings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStringsTest {
    @Test
    fun constructorsStayWithinDexArgumentLimit() {
        assertTrue(
            "Localization constructors must stay within the DEX method-argument limit",
            AppStrings::class.java.declaredConstructors.all { it.parameterCount < 255 }
        )
    }

    @Test
    fun bothLocalesInitializeAndExposeValues() {
        assertEquals("Chats", EnStrings.navChats)
        assertEquals("GhostKey", ArStrings.appName)
        assertTrue(EnStrings.verifySafetyNumberBtn.isNotBlank())
        assertTrue(ArStrings.verifySafetyNumberBtn.isNotBlank())
        assertTrue(EnStrings.transportDeliveredE2ee.isNotBlank())
        assertTrue(ArStrings.transportDeliveredE2ee.isNotBlank())
        assertTrue(EnStrings.relayTrustSectionTitle.isNotBlank())
        assertTrue(ArStrings.relayTrustSectionTitle.isNotBlank())
        assertTrue(EnStrings.splitRoutingTitle.isNotBlank())
        assertTrue(ArStrings.splitRoutingTitle.isNotBlank())
        assertTrue(EnStrings.e2eeReceiptsTitle.isNotBlank())
        assertTrue(ArStrings.e2eeReceiptsTitle.isNotBlank())
        assertTrue(EnStrings.backupRelayUrlLabel.isNotBlank())
        assertTrue(ArStrings.backupRelayUrlLabel.isNotBlank())
        assertTrue(EnStrings.unverifiedContactBannerText.isNotBlank())
        assertTrue(ArStrings.unverifiedContactBannerText.isNotBlank())
        assertTrue(EnStrings.importRelayBtn.isNotBlank())
        assertTrue(ArStrings.importRelayBtn.isNotBlank())
        assertTrue(EnStrings.importRelayConnectBtn.isNotBlank())
        assertTrue(ArStrings.importRelayConnectBtn.isNotBlank())
        assertTrue(EnStrings.importRelaySaveBackupBtn.isNotBlank())
        assertTrue(ArStrings.importRelaySaveBackupBtn.isNotBlank())
        assertTrue(EnStrings.importRelayHandshakeTitle.isNotBlank())
        assertTrue(ArStrings.importRelayHandshakeTitle.isNotBlank())
        assertTrue(EnStrings.importRelayOnionBadge.isNotBlank())
        assertTrue(ArStrings.importRelayOnionBadge.isNotBlank())
        assertTrue(EnStrings.shareRelayQrTitle.isNotBlank())
        assertTrue(ArStrings.shareRelayQrTitle.isNotBlank())
        assertTrue(EnStrings.ghostRelayTitle.isNotBlank())
        assertTrue(ArStrings.ghostRelayTitle.isNotBlank())
        assertTrue(EnStrings.ghostRelaySheetSteps.isNotBlank())
        assertTrue(ArStrings.ghostRelaySheetSteps.isNotBlank())
        assertTrue(EnStrings.settingsCategoryCore.isNotBlank())
        assertTrue(ArStrings.settingsCategoryCore.isNotBlank())
        assertTrue(EnStrings.settingsCategoryPreferences.isNotBlank())
        assertTrue(ArStrings.settingsCategoryPreferences.isNotBlank())
        assertTrue(EnStrings.settingsAppearanceBgTitle.isNotBlank())
        assertTrue(ArStrings.settingsAppearanceBgTitle.isNotBlank())
        assertTrue(EnStrings.settingsDangerZoneGroup.isNotBlank())
        assertTrue(ArStrings.settingsDangerZoneGroup.isNotBlank())
        assertTrue(EnStrings.relayAutoConnectHint.isNotBlank())
        assertTrue(ArStrings.relayAutoConnectHint.isNotBlank())
        assertTrue(EnStrings.relayInvalidUrlHint.isNotBlank())
        assertTrue(ArStrings.relayInvalidUrlHint.isNotBlank())
        assertTrue(EnStrings.backupRelayExplanation.isNotBlank())
        assertTrue(ArStrings.backupRelayExplanation.isNotBlank())
        assertTrue(EnStrings.reconnectNowBtn.isNotBlank())
        assertTrue(ArStrings.reconnectNowBtn.isNotBlank())
        assertTrue(EnStrings.backupSameAsPrimaryHint.isNotBlank())
        assertTrue(ArStrings.backupSameAsPrimaryHint.isNotBlank())
        assertTrue(EnStrings.mediaProtectedRamOnlyChip.isNotBlank())
        assertTrue(ArStrings.mediaProtectedRamOnlyChip.isNotBlank())
        assertTrue(EnStrings.mediaAllowSaveChip.isNotBlank())
        assertTrue(ArStrings.mediaAllowSaveChip.isNotBlank())
        assertTrue(EnStrings.scheduleMessageTitle.isNotBlank())
        assertTrue(ArStrings.scheduleMessageTitle.isNotBlank())
        assertTrue(EnStrings.persistScheduledTitle.isNotBlank())
        assertTrue(ArStrings.persistScheduledTitle.isNotBlank())
        assertTrue(EnStrings.avatarPrivacyTitle.isNotBlank())
        assertTrue(ArStrings.avatarPrivacyTitle.isNotBlank())
        assertTrue(EnStrings.avatarPrivacyUnverifiedNote.isNotBlank())
        assertTrue(ArStrings.avatarPrivacyUnverifiedNote.isNotBlank())
        assertTrue(EnStrings.quickReactionsTitle.isNotBlank())
        assertTrue(ArStrings.quickReactionsTitle.isNotBlank())
        assertTrue(EnStrings.chatFoldersTitle.isNotBlank())
        assertTrue(ArStrings.chatFoldersTitle.isNotBlank())
        assertTrue(EnStrings.fontSizeTitle.isNotBlank())
        assertTrue(ArStrings.fontSizeTitle.isNotBlank())
        assertTrue(EnStrings.useSystemFontTitle.isNotBlank())
        assertTrue(ArStrings.useSystemFontTitle.isNotBlank())
        assertTrue(EnStrings.remindMeLaterBtn.isNotBlank())
        assertTrue(ArStrings.remindMeLaterBtn.isNotBlank())
        assertTrue(EnStrings.searchInChatAction.isNotBlank())
        assertTrue(ArStrings.searchInChatAction.isNotBlank())
    }
}
