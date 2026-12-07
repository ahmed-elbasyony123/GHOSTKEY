package com.ghostkey.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.GhostBitmapCache
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.avatarColorFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

/**
 * Shared Telegram-style avatar rendering an optional EXIF-stripped Base64 bitmap (decoded
 * asynchronously off the main thread and cached in [GhostBitmapCache]), a Saved Messages bookmark
 * badge, or a deterministic hash-colored letter/group circle.
 */
@Composable
fun AvatarView(
    title: String,
    seed: String,
    avatarBase64: String? = null,
    isGroup: Boolean = false,
    isSavedMessages: Boolean = false,
    isVerifiedRing: Boolean = false,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val cacheKey = remember(avatarBase64) {
        if (avatarBase64.isNullOrBlank()) null else "avatar_${avatarBase64.hashCode()}_${avatarBase64.length}"
    }
    val decodedBitmap by produceState<ImageBitmap?>(
        initialValue = cacheKey?.let { GhostBitmapCache.get(it) },
        cacheKey
    ) {
        if (cacheKey == null || avatarBase64.isNullOrBlank()) {
            value = null
            return@produceState
        }
        val cached = GhostBitmapCache.get(cacheKey)
        if (cached != null) {
            value = cached
            return@produceState
        }
        val decoded = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = Base64.getDecoder().decode(avatarBase64)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
        if (decoded != null) GhostBitmapCache.put(cacheKey, decoded)
        value = decoded
    }

    val trimmedTitle = title.trim()
    val letter = if (trimmedTitle.isNotEmpty()) {
        String(Character.toChars(trimmedTitle.codePointAt(0))).uppercase()
    } else "G"
    val bgColor = remember(seed, isGroup) { avatarColorFor(seed.ifBlank { title }) }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(
                if (isSavedMessages) {
                    Modifier.background(
                        Brush.linearGradient(
                            colors = listOf(palette.accent, palette.accent.copy(alpha = 0.72f))
                        )
                    )
                } else {
                    Modifier.background(bgColor)
                }
            )
            .then(
                if (isVerifiedRing && !isSavedMessages) {
                    Modifier.border(1.5.dp, palette.connected.copy(alpha = 0.75f), CircleShape)
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            isSavedMessages -> {
                Icon(
                    imageVector = ExtraIcons.Bookmark,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.50f)
                )
            }
            decodedBitmap != null -> {
                Image(
                    bitmap = decodedBitmap!!,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
            isGroup -> {
                Icon(
                    imageVector = AppIcons.Groups,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f)
                )
            }
            else -> {
                Text(
                    text = letter,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.40f).sp
                )
            }
        }
    }
}
