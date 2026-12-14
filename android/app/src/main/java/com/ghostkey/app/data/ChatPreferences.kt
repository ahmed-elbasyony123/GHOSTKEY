package com.ghostkey.app.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class AppFontScale(val code: String, val multiplier: Float) {
    SMALL("small", 0.88f),
    DEFAULT("default", 1.0f),
    LARGE("large", 1.14f),
    EXTRA_LARGE("xlarge", 1.28f);

    companion object {
        fun fromCode(code: String?): AppFontScale =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DEFAULT
    }
}

enum class LastUnlockMethod(val code: String) {
    PIN("pin"),
    BIOMETRIC("biometric");

    companion object {
        fun fromCode(code: String?): LastUnlockMethod =
            if (code.equals("biometric", ignoreCase = true)) BIOMETRIC else PIN
    }
}

@Immutable
data class ChatFolder(
    val id: String,
    val name: String,
    val chatIds: Set<String> = emptySet()
)

object QuickReactionsCodec {
    const val MAX_QUICK_REACTIONS = 12
    const val MIN_QUICK_REACTIONS = 1
    const val MAX_EMOJI_LENGTH = 16

    val CURATED_REACTION_POOL = listOf(
        "❤️", "👍", "😂", "😮", "😢", "🙏", "🔥", "🎉",
        "👏", "🤔", "🤯", "💯", "👀", "🫡", "🤝", "⚡",
        "🛡️", "👻", "🦉", "🚀", "✨", "✅", "❌", "🫶"
    )

    fun normalize(raw: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        for (item in raw) {
            val clean = item.trim()
            if (clean.isNotEmpty() && clean.length <= MAX_EMOJI_LENGTH) {
                seen.add(clean)
                if (seen.size >= MAX_QUICK_REACTIONS) break
            }
        }
        return if (seen.size < MIN_QUICK_REACTIONS) DEFAULT_QUICK_REACTIONS else seen.toList()
    }

    fun encode(emojis: List<String>): String {
        val normalized = normalize(emojis)
        val arr = JSONArray()
        normalized.forEach { arr.put(it) }
        return arr.toString()
    }

    fun decode(json: String?): List<String> {
        val trimmed = json?.trim().orEmpty()
        if (trimmed.isEmpty()) return DEFAULT_QUICK_REACTIONS
        val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return DEFAULT_QUICK_REACTIONS
        val collected = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val value = arr.optString(i, "")
            if (value.isNotBlank()) collected.add(value)
        }
        return normalize(collected)
    }
}

object ChatFolderCodec {
    const val MAX_CHAT_FOLDERS = 12
    const val MAX_FOLDER_NAME_LEN = 24

    fun normalize(raw: List<ChatFolder>): List<ChatFolder> {
        val seenIds = HashSet<String>()
        val out = ArrayList<ChatFolder>(minOf(raw.size, MAX_CHAT_FOLDERS))
        for (folder in raw) {
            val id = folder.id.trim()
            val name = folder.name.trim().take(MAX_FOLDER_NAME_LEN)
            if (id.isEmpty() || name.isEmpty() || !seenIds.add(id)) continue
            val cleanChats = folder.chatIds.mapNotNull { cid -> cid.trim().ifEmpty { null } }.toSet()
            out.add(ChatFolder(id = id, name = name, chatIds = cleanChats))
            if (out.size >= MAX_CHAT_FOLDERS) break
        }
        return out
    }

    fun encode(folders: List<ChatFolder>): String {
        val normalized = normalize(folders)
        val arr = JSONArray()
        normalized.forEach { folder ->
            val chatArr = JSONArray()
            folder.chatIds.forEach { chatArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", folder.id)
                    put("name", folder.name)
                    put("chatIds", chatArr)
                }
            )
        }
        return arr.toString()
    }

    fun decode(json: String?): List<ChatFolder> {
        val trimmed = json?.trim().orEmpty()
        if (trimmed.isEmpty()) return emptyList()
        val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        val collected = ArrayList<ChatFolder>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val name = obj.optString("name", "").trim()
            if (id.isEmpty() || name.isEmpty()) continue
            val chatArr = obj.optJSONArray("chatIds")
            val chatIds = LinkedHashSet<String>()
            if (chatArr != null) {
                for (j in 0 until chatArr.length()) {
                    val cid = chatArr.optString(j, "").trim()
                    if (cid.isNotEmpty()) chatIds.add(cid)
                }
            }
            collected.add(ChatFolder(id = id, name = name, chatIds = chatIds))
        }
        return normalize(collected)
    }
}
