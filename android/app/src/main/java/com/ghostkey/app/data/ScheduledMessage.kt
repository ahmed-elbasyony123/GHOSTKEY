package com.ghostkey.app.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/**
 * Outgoing message queued for delayed delivery.
 * Stored strictly in volatile RAM by default; optional encrypted persistence via
 * [SecureStore] is controlled by user preference when Ephemeral Mode is disabled.
 */
@Immutable
data class ScheduledMessage(
    val id: String,
    val chatId: String,
    val isGroup: Boolean,
    val targetName: String,
    val text: String,
    val replyToId: String? = null,
    val scheduledAtMs: Long,
    val createdAtMs: Long = System.currentTimeMillis()
)

internal object ScheduledMessageCodec {
    const val MAX_SCHEDULED_MESSAGES = 50

    fun encode(items: List<ScheduledMessage>): String {
        val arr = JSONArray()
        items.take(MAX_SCHEDULED_MESSAGES).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("chatId", item.chatId)
                    put("isGroup", item.isGroup)
                    put("targetName", item.targetName)
                    put("text", item.text)
                    item.replyToId?.takeIf { it.isNotBlank() }?.let { put("replyToId", it) }
                    put("scheduledAtMs", item.scheduledAtMs)
                    put("createdAtMs", item.createdAtMs)
                }
            )
        }
        return arr.toString()
    }

    fun decode(rawJson: String): List<ScheduledMessage> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        val out = ArrayList<ScheduledMessage>(minOf(arr.length(), MAX_SCHEDULED_MESSAGES))
        for (i in 0 until arr.length()) {
            if (out.size >= MAX_SCHEDULED_MESSAGES) break
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val chatId = obj.optString("chatId", "").trim()
            val text = obj.optString("text", "")
            val scheduledAtMs = obj.optLong("scheduledAtMs", -1L)
            if (id.isEmpty() || chatId.isEmpty() || text.isBlank() || scheduledAtMs <= 0L) continue
            out += ScheduledMessage(
                id = id,
                chatId = chatId,
                isGroup = obj.optBoolean("isGroup", false),
                targetName = obj.optString("targetName", ""),
                text = text,
                replyToId = obj.optString("replyToId", "").trim().ifEmpty { null },
                scheduledAtMs = scheduledAtMs,
                createdAtMs = obj.optLong("createdAtMs", scheduledAtMs)
            )
        }
        return out.sortedBy { it.scheduledAtMs }
    }
}
