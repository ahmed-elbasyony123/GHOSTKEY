package com.ghostkey.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPreferencesTest {

    @Test
    fun quickReactionsCodecNormalizesDeduplicatesCapsAndFallsBack() {
        val raw = listOf(" 🔥 ", "", "🚀", "🔥", "12345678901234567", "🫡")
        val normalized = QuickReactionsCodec.normalize(raw)
        assertEquals(listOf("🔥", "🚀", "🫡"), normalized)

        val encoded = QuickReactionsCodec.encode(normalized)
        assertEquals(normalized, QuickReactionsCodec.decode(encoded))

        val tooMany = (1..20).map { "E$it" }
        assertEquals(QuickReactionsCodec.MAX_QUICK_REACTIONS, QuickReactionsCodec.normalize(tooMany).size)

        assertEquals(DEFAULT_QUICK_REACTIONS, QuickReactionsCodec.decode(null))
        assertEquals(DEFAULT_QUICK_REACTIONS, QuickReactionsCodec.decode("not-json"))
        assertEquals(DEFAULT_QUICK_REACTIONS, QuickReactionsCodec.decode("[]"))
    }

    @Test
    fun chatFolderCodecRoundTripsCapsAndSanitizes() {
        val longName = "X".repeat(ChatFolderCodec.MAX_FOLDER_NAME_LEN + 10)
        val folders = listOf(
            ChatFolder(id = "f1", name = " Work ", chatIds = setOf("c1", " ", "c2")),
            ChatFolder(id = "f1", name = "Duplicate Id", chatIds = setOf("c3")),
            ChatFolder(id = "", name = "NoId", chatIds = setOf("c4")),
            ChatFolder(id = "f2", name = longName, chatIds = setOf("c5"))
        )

        val encoded = ChatFolderCodec.encode(folders)
        val decoded = ChatFolderCodec.decode(encoded)

        assertEquals(2, decoded.size)
        assertEquals("f1", decoded[0].id)
        assertEquals("Work", decoded[0].name)
        assertEquals(setOf("c1", "c2"), decoded[0].chatIds)
        assertEquals("f2", decoded[1].id)
        assertEquals(ChatFolderCodec.MAX_FOLDER_NAME_LEN, decoded[1].name.length)

        val extraFolders = (1..(ChatFolderCodec.MAX_CHAT_FOLDERS + 5)).map {
            ChatFolder(id = "id-$it", name = "Folder $it", chatIds = setOf("c-$it"))
        }
        assertEquals(ChatFolderCodec.MAX_CHAT_FOLDERS, ChatFolderCodec.normalize(extraFolders).size)

        assertTrue(ChatFolderCodec.decode("corrupted").isEmpty())
    }

    @Test
    fun appFontScaleParsesAllKnownCodesAndFallsBackToDefault() {
        assertEquals(AppFontScale.SMALL, AppFontScale.fromCode("small"))
        assertEquals(AppFontScale.DEFAULT, AppFontScale.fromCode("default"))
        assertEquals(AppFontScale.LARGE, AppFontScale.fromCode("LARGE"))
        assertEquals(AppFontScale.EXTRA_LARGE, AppFontScale.fromCode("xlarge"))
        assertEquals(AppFontScale.DEFAULT, AppFontScale.fromCode("unknown"))
        assertEquals(AppFontScale.DEFAULT, AppFontScale.fromCode(null))
    }

    @Test
    fun lastUnlockMethodParsesBiometricAndFallsBackToPin() {
        assertEquals(LastUnlockMethod.BIOMETRIC, LastUnlockMethod.fromCode("biometric"))
        assertEquals(LastUnlockMethod.BIOMETRIC, LastUnlockMethod.fromCode("BIOMETRIC"))
        assertEquals(LastUnlockMethod.PIN, LastUnlockMethod.fromCode("pin"))
        assertEquals(LastUnlockMethod.PIN, LastUnlockMethod.fromCode("other"))
        assertEquals(LastUnlockMethod.PIN, LastUnlockMethod.fromCode(null))
    }
}
