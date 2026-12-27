package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ModeComment
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.Post
import com.example.data.Profile
import com.example.data.StoryGroup
import com.example.data.UiState
import com.example.data.formatCompactCount
import com.example.data.formatRelativeTime
import com.example.ui.PrismViewModel
import com.example.ui.components.PrismAvatar
import com.example.ui.components.PrismGradientButton
import com.example.ui.components.PrismMediaImage
import com.example.ui.components.PrismWordmark
import com.example.ui.components.VideoBadgeOverlay
import com.example.ui.theme.LikeRed
import com.example.ui.theme.PrismCoral
import kotlinx.coroutines.delay

@Composable
fun HomeFeedScreen(
    viewModel: PrismViewModel,
    onOpenStoryGroup: (StoryGroup) -> Unit,
    onOpenCreatePost: () -> Unit,
    onOpenCreateStory: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenComments: (Post) -> Unit,
    onOpenMessages: () -> Unit,
    onMessageCreator: (Profile) -> Unit,
    onOpenAccounts: () -> Unit = {},
) {
    val myProfile by viewModel.myProfile.collectAsStateWithLifecycle()
    val postsState by viewModel.postsState.collectAsStateWithLifecycle()
    val storyGroups by viewModel.storyGroups.collectAsStateWithLifecycle()
    val profilesMap by viewModel.profilesMap.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val savedPostIds by viewModel.savedPostIds.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadMessagesCount.collectAsStateWithLifecycle()
    val currentUserId by viewModel.activeUserIdFlow.collectAsStateWithLifecycle()

    val myStoryGroup = storyGroups.firstOrNull { it.authorId == currentUserId }
    val otherStoryGroups = storyGroups.filter { it.authorId != currentUserId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Editorial Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PrismWordmark()

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!viewModel.isCloudMode) {
                    Surface(
                        onClick = onOpenAccounts,
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("home_local_mode_chip"),
                    ) {
                        Text(
                            text = stringResource(R.string.account_local_badge),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = onOpenMessages,
                        modifier = Modifier.testTag("home_messages_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = stringResource(R.string.nav_messages),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    if (unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(PrismCoral),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = unreadCount.coerceAtMost(9).toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Stories Tray
            item(key = "stories_tray") {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "my_story") {
                        StoryTrayItem(
                            label = stringResource(R.string.stories_your_story),
                            displayName = myProfile.displayName,
                            avatarData = myProfile.avatarData,
                            avatarUrl = myProfile.avatarUrl,
                            hasActiveStory = myStoryGroup != null,
                            hasUnseen = myStoryGroup?.hasUnseen == true,
                            showAddBadge = myStoryGroup == null,
                            onClick = {
                                if (myStoryGroup != null) onOpenStoryGroup(myStoryGroup)
                                else onOpenCreateStory()
                            },
                            modifier = Modifier.testTag("story_tray_self"),
                        )
                    }
                    items(otherStoryGroups, key = { it.authorId }) { group ->
                        StoryTrayItem(
                            label = group.authorUsername,
                            displayName = group.authorDisplayName,
                            avatarData = group.authorAvatarData,
                            avatarUrl = group.authorAvatarUrl,
                            hasActiveStory = true,
                            hasUnseen = group.hasUnseen,
                            showAddBadge = false,
                            onClick = { onOpenStoryGroup(group) },
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    thickness = 0.8.dp,
                )
            }

            when (val state = postsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = PrismCoral)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        item {
                            EmptyFeedCard(onCreatePost = onOpenCreatePost)
                        }
                    } else {
                        items(state.data, key = { it.id }) { post ->
                            val authorProfile = profilesMap[post.authorId]
                            val hasStory = storyGroups.firstOrNull { it.authorId == post.authorId }
                            PostFeedCard(
                                post = post,
                                authorProfile = authorProfile,
                                authorStoryGroup = hasStory,
                                currentUserId = currentUserId,
                                isFollowing = post.authorId in followingIds,
                                isSaved = post.id in savedPostIds,
                                viewModel = viewModel,
                                onOpenProfile = onOpenProfile,
                                onOpenStory = onOpenStoryGroup,
                                onOpenComments = { onOpenComments(post) },
                                onMessageCreator = {
                                    val target = authorProfile ?: Profile(
                                        id = post.authorId,
                                        userId = post.authorId,
                                        username = post.authorUsername,
                                        displayName = post.authorDisplayName,
                                        avatarData = post.authorAvatarData,
                                        avatarUrl = post.authorAvatarUrl,
                                    )
                                    onMessageCreator(target)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryTrayItem(
    label: String,
    displayName: String,
    avatarData: String,
    avatarUrl: String,
    hasActiveStory: Boolean,
    hasUnseen: Boolean,
    showAddBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PrismAvatar(
            displayName = displayName,
            avatarData = avatarData,
            avatarUrl = avatarUrl,
            size = 58.dp,
            hasActiveStory = hasActiveStory,
            hasUnseenStory = hasUnseen,
            showAddBadge = showAddBadge,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyFeedCard(onCreatePost: () -> Unit) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_feed)
    } else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .padding(horizontal = 28.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            model = R.drawable.img_empty_feed,
            contentDescription = "Empty feed camera illustration",
            placeholder = previewPainter,
            error = previewPainter,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(24.dp)),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.feed_empty_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.feed_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        PrismGradientButton(
            text = stringResource(R.string.feed_create_first_post),
            onClick = onCreatePost,
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .testTag("empty_feed_create_button"),
        )
    }
}

@Composable
fun PostFeedCard(
    post: Post,
    authorProfile: Profile?,
    authorStoryGroup: StoryGroup?,
    currentUserId: String,
    isFollowing: Boolean,
    isSaved: Boolean,
    viewModel: PrismViewModel,
    onOpenProfile: (String) -> Unit,
    onOpenStory: (StoryGroup) -> Unit,
    onOpenComments: () -> Unit,
    onMessageCreator: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val likesState by remember(post.id) { viewModel.observePostLikes(post.id) }
        .collectAsStateWithLifecycle(initialValue = UiState.Loading)
    val isLiked = (likesState as? UiState.Success)?.data?.contains(currentUserId) == true

    var showHeartBurst by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(650L)
            showHeartBurst = false
        }
    }

    val likeScale by animateFloatAsState(
        targetValue = if (isLiked) 1.15f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "like_scale",
    )

    val displayUsername = authorProfile?.username?.ifBlank { post.authorUsername } ?: post.authorUsername
    val displayAvatarData = authorProfile?.avatarData?.ifBlank { post.authorAvatarData } ?: post.authorAvatarData
    val displayAvatarUrl = authorProfile?.avatarUrl?.ifBlank { post.authorAvatarUrl } ?: post.authorAvatarUrl
    val isMine = post.authorId == currentUserId

    Column(
        modifier = modifier
            .padding(top = 6.dp, bottom = 14.dp)
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        if (authorStoryGroup != null) onOpenStory(authorStoryGroup)
                        else onOpenProfile(post.authorId)
                    }
            ) {
                PrismAvatar(
                    displayName = post.authorDisplayName,
                    avatarData = displayAvatarData,
                    avatarUrl = displayAvatarUrl,
                    size = 38.dp,
                    hasActiveStory = authorStoryGroup != null,
                    hasUnseenStory = authorStoryGroup?.hasUnseen == true,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenProfile(post.authorId) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayUsername,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "• ${formatRelativeTime(post.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (post.location.isNotBlank()) {
                    Text(
                        text = post.location,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!isMine && !isFollowing) {
                TextButton(
                    onClick = { viewModel.toggleFollow(post.authorId) },
                    modifier = Modifier.testTag("post_follow_button"),
                ) {
                    Text(
                        text = stringResource(R.string.feed_follow),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = PrismCoral,
                    )
                }
            }

            if (isMine) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreHoriz,
                            contentDescription = stringResource(R.string.cd_more_options),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.feed_delete_post),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                viewModel.deletePost(post.id)
                            },
                        )
                    }
                }
            }
        }

        // Edge-to-edge media frame with double-tap heart burst
        val ratio = post.aspectRatio.toFloat().coerceIn(0.75f, 1.45f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .pointerInput(post.id, isLiked) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (!isLiked) viewModel.toggleLike(post.id, false)
                            showHeartBurst = true
                        },
                        onTap = { onOpenComments() },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            PrismMediaImage(
                mediaData = post.mediaData,
                mediaUrl = post.mediaUrl,
                contentDescription = post.caption.ifBlank { "Post by $displayUsername" },
                modifier = Modifier.fillMaxSize(),
            )

            if (post.mediaType == "video") {
                VideoBadgeOverlay(
                    durationMs = post.durationMs,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showHeartBurst,
                enter = scaleIn(initialScale = 0.3f, animationSpec = spring(Spring.DampingRatioMediumBouncy)) + fadeIn(),
                exit = scaleOut(targetScale = 1.4f) + fadeOut(),
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(92.dp),
                )
            }
        }

        // Actions Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { viewModel.toggleLike(post.id, isLiked) },
                modifier = Modifier.testTag("like_post_button"),
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = stringResource(R.string.cd_like_post),
                    tint = if (isLiked) LikeRed else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .size(26.dp)
                        .scale(likeScale),
                )
            }
            IconButton(
                onClick = onOpenComments,
                modifier = Modifier.testTag("comment_post_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ModeComment,
                    contentDescription = stringResource(R.string.cd_comment_post),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(24.dp),
                )
            }
            if (!isMine) {
                IconButton(onClick = onMessageCreator) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Send,
                        contentDescription = stringResource(R.string.feed_share_dm),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(23.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { viewModel.toggleSavePost(post.id) }) {
                Icon(
                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.feed_bookmark_post),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(25.dp),
                )
            }
        }

        // Likes, Caption, Comments link
        Column(modifier = Modifier.padding(horizontal = 14.dp)) {
            if (post.likesCount > 0L) {
                Text(
                    text = stringResource(R.string.feed_likes_format, post.likesCount),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(3.dp))
            }
            if (post.caption.isNotBlank()) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(displayUsername)
                            append(" ")
                        }
                        append(post.caption)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
            }
            if (post.commentsCount > 0L) {
                Text(
                    text = stringResource(R.string.feed_comments_format, post.commentsCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable(onClick = onOpenComments)
                        .padding(vertical = 4.dp),
                )
            }
        }
    }
}
