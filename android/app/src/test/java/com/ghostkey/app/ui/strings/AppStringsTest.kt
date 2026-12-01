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
    }
}
