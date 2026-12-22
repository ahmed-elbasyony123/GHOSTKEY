package com.ghostkey.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementEasterEggTest {

    @Test
    fun matchesSendNudesCaseInsensitivelyWithWhitespace() {
        assertTrue(EasterEggAchievementDetector.matchesSendNudes("send nudes"))
        assertTrue(EasterEggAchievementDetector.matchesSendNudes("hey SEND   NUDES pls"))
        assertTrue(EasterEggAchievementDetector.matchesSendNudes("Send Nudes!"))
        assertFalse(EasterEggAchievementDetector.matchesSendNudes("send notes"))
        assertFalse(EasterEggAchievementDetector.matchesSendNudes("resend nudesplease"))
    }

    @Test
    fun buildsStarterGoonerFirstAndBigGoonerSecond() {
        val first = EasterEggAchievementDetector.buildEventForCount(1, id = 1L)
        assertEquals(EasterEggTier.STARTER_GOONER, first.tier)
        assertEquals("Starter Gooner", first.title)

        val second = EasterEggAchievementDetector.buildEventForCount(2, id = 2L)
        assertEquals(EasterEggTier.BIG_GOONER, second.tier)
        assertEquals("Big Gooner", second.title)

        val third = EasterEggAchievementDetector.buildEventForCount(3, id = 3L)
        assertEquals(EasterEggTier.BIG_GOONER, third.tier)
        assertEquals("Big Gooner", third.title)
    }
}
