package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.Profile
import com.example.data.StoryGroup
import com.example.data.formatRelativeTime
import com.example.ui.components.PrismAvatar
import com.example.ui.components.PrismMediaImage
import com.example.ui.theme.StoryPaletteGradients
import kotlinx.coroutines.delay

private val StoryQuickReactions = listOf("❤️", "🔥", "😍", "👏", "😂")

@Composable
fun StoryViewerOverlay(
    storyGroup: StoryGroup,
    currentUserId: String,
    recipientProfile: Profile,
    onMarkViewed: (String) -> Unit,
    onReplyToStory: (storyId: String, preview: String, text: String) -> Unit,
    onDeleteStory: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onClose: () -> Unit,
) {
    androidx.activity.compose.BackHandler(onBack = onClose)

    var index by remember(storyGroup.authorId) { mutableIntStateOf(0) }
    var progress by remember(storyGroup.authorId, index) { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }

    val safeIndex = index.coerceIn(0, (storyGroup.stories.size - 1).coerceAtLeast(0))
    val currentStory = storyGroup.stories.getOrNull(safeIndex) ?: run {
        onClose()
        return
    }
    val isMine = currentStory.authorId == currentUserId

    LaunchedEffect(currentStory.id) {
        onMarkViewed(currentStory.id)
    }

    LaunchedEffect(currentStory.id, isPaused, replyText.isNotEmpty()) {
        if (isPaused || replyText.isNotEmpty()) return@LaunchedEffect
        val durationMs = if (currentStory.mediaType == "video" && currentStory.durationMs > 0L) {
            currentStory.durationMs.coerceIn(5000L, 15000L)
        } else {
            5500L
        }
        val stepMs = 50L
        while (progress < 1f) {
            delay(stepMs)
            progress = (progress + stepMs.toFloat() / durationMs.toFloat()).coerceAtMost(1f)
        }
        if (safeIndex < storyGroup.stories.lastIndex) {
            index = safeIndex + 1
            progress = 0f
        } else {
            onClose()
        }
    }

    val gradientColors = StoryPaletteGradients[
        currentStory.bgPalette.toInt().coerceIn(0, StoryPaletteGradients.lastIndex)
    ]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .imePadding(),
    ) {
        // Story Media / Text Canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(gradientColors))
                .pointerInput(safeIndex, storyGroup.stories.size) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width * 0.32f) {
                                if (safeIndex > 0) {
                                    index = safeIndex - 1
                                    progress = 0f
                                } else {
                                    progress = 0f
                                }
                            } else {
                                if (safeIndex < storyGroup.stories.lastIndex) {
                                    index = safeIndex + 1
                                    progress = 0f
                                } else {
                                    onClose()
                                }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            when (currentStory.mediaType) {
                "text" -> {
                    Text(
                        text = currentStory.caption,
                        style = MaterialTheme.typography.displayMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                }
                "video" -> {
                    val playableUrl = currentStory.mediaUrl.ifBlank { currentStory.videoLocalUri }
                    if (playableUrl.isNotBlank()) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.parse(playableUrl))
                                    setMediaController(MediaController(ctx).apply { setAnchorView(this@apply) })
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        start()
                                    }
                                    setOnErrorListener { _, _, _ -> true }
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        PrismMediaImage(
                            mediaData = currentStory.mediaData,
                            mediaUrl = currentStory.mediaUrl,
                            contentDescription = "Story video frame",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
                else -> {
                    PrismMediaImage(
                        mediaData = currentStory.mediaData,
                        mediaUrl = currentStory.mediaUrl,
                        contentDescription = currentStory.caption.ifBlank { "Story photo" },
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }

            if (currentStory.mediaType != "text" && currentStory.caption.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 110.dp),
                ) {
                    Text(
                        text = currentStory.caption,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Top Progress Bars & Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                storyGroup.stories.forEachIndexed { idx, _ ->
                    val segProgress = when {
                        idx < safeIndex -> 1f
                        idx == safeIndex -> progress
                        else -> 0f
                    }
                    LinearProgressIndicator(
                        progress = { segProgress },
                        modifier = Modifier
                            .weight(1f)
                            .height(2.8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.34f),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            onClose()
                            onOpenProfile(storyGroup.authorId)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PrismAvatar(
                        displayName = storyGroup.authorDisplayName,
                        avatarData = storyGroup.authorAvatarData,
                        avatarUrl = storyGroup.authorAvatarUrl,
                        size = 36.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = storyGroup.authorUsername,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formatRelativeTime(currentStory.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }

                if (isMine) {
                    IconButton(onClick = { onDeleteStory(currentStory.id) }) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = Color.White,
                        )
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("story_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White,
                    )
                }
            }
        }

        // Bottom Bar: Viewer count (self) OR Reply / Emoji Reactions (others)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isMine) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.5f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Visibility,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.stories_views_format, currentStory.viewCount),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }
                }
            } else {
                // Quick Emoji Reactions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    StoryQuickReactions.forEach { emoji ->
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .size(48.dp)
                                .clickable {
                                    onReplyToStory(
                                        currentStory.id,
                                        currentStory.caption.ifBlank { currentStory.mediaType.replaceFirstChar { it.uppercase() } },
                                        emoji,
                                    )
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }

                // Story Reply Message Box
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { if (it.length <= 500) replyText = it },
                        placeholder = {
                            Text(
                                stringResource(R.string.stories_reply_placeholder),
                                color = Color.White.copy(alpha = 0.7f),
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.55f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.White,
                            focusedContainerColor = Color.Black.copy(alpha = 0.38f),
                            unfocusedContainerColor = Color.Black.copy(alpha = 0.38f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("story_reply_input"),
                    )
                    IconButton(
                        onClick = {
                            val msg = replyText.trim()
                            if (msg.isNotEmpty()) {
                                onReplyToStory(
                                    currentStory.id,
                                    currentStory.caption.ifBlank { "${recipientProfile.username}'s ${currentStory.mediaType}" },
                                    msg,
                                )
                                replyText = ""
                            }
                        },
                        enabled = replyText.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (replyText.isNotBlank()) Color.White else Color.White.copy(alpha = 0.25f))
                            .testTag("story_reply_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.feed_send),
                            tint = if (replyText.isNotBlank()) Color.Black else Color.White,
                        )
                    }
                }
            }
        }
    }
}
