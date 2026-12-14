package com.ghostkey.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledMessageTest {

    @Test
    fun codecRoundTripsSortedAndFiltersMalformedEntries() {
        val t2 = 1_800_000_200_000L
        val t1 = 1_800_000_100_000L
        val items = listOf(
            ScheduledMessage(
                id = "id-2",
                chatId = "chat-b",
                isGroup = true,
                targetName = "Ops",
                text = "Second message",
                replyToId = "rep-1",
                scheduledAtMs = t2,
                createdAtMs = 1_799_999_000_000L
            ),
            ScheduledMessage(
                id = "id-1",
                chatId = "chat-a",
                isGroup = false,
                targetName = "Alice",
                text = "First message",
                scheduledAtMs = t1,
                createdAtMs = 1_799_999_000_000L
            )
        )
        val encoded = ScheduledMessageCodec.encode(items)
        val decoded = ScheduledMessageCodec.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals("id-1", decoded[0].id)
        assertEquals("id-2", decoded[1].id)
        assertEquals("rep-1", decoded[1].replyToId)
        assertTrue(decoded[1].isGroup)

        val corrupted = """[{"id":"","chatId":"x","text":"bad","scheduledAtMs":123},{"id":"ok","chatId":"c","text":"hi","scheduledAtMs":999999}]"""
        val filtered = ScheduledMessageCodec.decode(corrupted)
        assertEquals(1, filtered.size)
        assertEquals("ok", filtered[0].id)
    }

    @Test
    fun codecEnforcesMaxQueueCap() {
        val extra = (1..(ScheduledMessageCodec.MAX_SCHEDULED_MESSAGES + 10)).map { idx ->
            ScheduledMessage(
                id = "m-$idx",
                chatId = "chat",
                isGroup = false,
                targetName = "Peer",
                text = "msg $idx",
                scheduledAtMs = 1_800_000_000_000L + idx * 1000L
            )
        }
        val decoded = ScheduledMessageCodec.decode(ScheduledMessageCodec.encode(extra))
        assertEquals(ScheduledMessageCodec.MAX_SCHEDULED_MESSAGES, decoded.size)
    }
}
