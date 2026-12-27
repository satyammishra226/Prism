package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaCodecUtil
import com.example.data.formatDuration
import com.example.ui.theme.PrismButtonBrush
import com.example.ui.theme.PrismCoral
import com.example.ui.theme.PrismStoryBrush
import com.example.ui.theme.PrismViolet

@Composable
fun PrismAvatar(
    displayName: String,
    avatarData: String = "",
    avatarUrl: String = "",
    size: Dp = 44.dp,
    hasActiveStory: Boolean = false,
    hasUnseenStory: Boolean = false,
    showAddBadge: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val decoded = remember(avatarData) { MediaCodecUtil.decodeDataUri(avatarData) }
    val ringWidth = if (size >= 60.dp) 2.5.dp else 2.dp
    val ringGap = if (size >= 60.dp) 3.dp else 2.dp

    val ringModifier = when {
        hasActiveStory && hasUnseenStory -> Modifier
            .border(ringWidth, PrismStoryBrush, CircleShape)
            .padding(ringGap + ringWidth)
        hasActiveStory && !hasUnseenStory -> Modifier
            .border(ringWidth, MaterialTheme.colorScheme.outline, CircleShape)
            .padding(ringGap + ringWidth)
        else -> Modifier
    }

    Box(
        modifier = modifier.size(if (hasActiveStory) size + (ringGap + ringWidth) * 2 else size),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(ringModifier)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            PrismCoral.copy(alpha = 0.22f),
                            PrismViolet.copy(alpha = 0.22f),
                        )
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                decoded != null -> Image(
                    bitmap = decoded.asImageBitmap(),
                    contentDescription = "$displayName avatar",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                avatarUrl.isNotBlank() -> AsyncImage(
                    model = avatarUrl,
                    contentDescription = "$displayName avatar",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                else -> Text(
                    text = displayName.trim().firstOrNull()?.uppercase() ?: "P",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            }
        }
        if (showAddBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(PrismCoral),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.stories_add),
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
fun PrismMediaImage(
    mediaData: String,
    mediaUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val decoded = remember(mediaData) { MediaCodecUtil.decodeDataUri(mediaData) }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when {
            decoded != null -> Image(
                bitmap = decoded.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
            mediaUrl.isNotBlank() -> AsyncImage(
                model = mediaUrl,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        }
    }
}

@Composable
fun VideoBadgeOverlay(
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.62f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = stringResource(R.string.cd_play_video),
                tint = Color.White,
                modifier = Modifier.size(14.dp),
            )
            if (durationMs > 0L) {
                Text(
                    text = formatDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun PrismGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (enabled) PrismButtonBrush
                else Brush.horizontalGradient(
                    listOf(
                        MaterialTheme.colorScheme.outline,
                        MaterialTheme.colorScheme.outline,
                    )
                )
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PrismFollowButton(
    isFollowing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        colors = if (isFollowing) {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
            )
        },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
    ) {
        Text(
            text = stringResource(if (isFollowing) R.string.feed_following else R.string.feed_follow),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

@Composable
fun PrismWordmark(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineLarge.copy(
            brush = PrismButtonBrush,
        ),
        modifier = modifier,
        maxLines = 1,
    )
}
