package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.MediaCodecUtil
import com.example.data.Post
import com.example.data.Profile
import com.example.data.StoryGroup
import com.example.data.UiState
import com.example.data.formatCompactCount
import com.example.ui.PrismViewModel
import com.example.ui.components.PrismAvatar
import com.example.ui.components.PrismFollowButton
import com.example.ui.components.PrismGradientButton
import com.example.ui.components.PrismMediaImage
import com.example.ui.components.VideoBadgeOverlay
import com.example.ui.theme.PrismCoral
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    userId: String,
    viewModel: PrismViewModel,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onOpenPost: (Post) -> Unit,
    onOpenStory: (StoryGroup) -> Unit,
    onOpenProfile: (String) -> Unit,
    onMessageUser: (Profile) -> Unit,
    onSignOut: () -> Unit,
    onOpenAccounts: () -> Unit = {},
) {
    if (showBackButton) BackHandler(onBack = onBack)

    val profilesMap by viewModel.profilesMap.collectAsStateWithLifecycle()
    val myProfile by viewModel.myProfile.collectAsStateWithLifecycle()
    val postsState by viewModel.postsState.collectAsStateWithLifecycle()
    val followsList by viewModel.followsList.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val savedPostIds by viewModel.savedPostIds.collectAsStateWithLifecycle()
    val storyGroups by viewModel.storyGroups.collectAsStateWithLifecycle()
    val activeUserId by viewModel.activeUserIdFlow.collectAsStateWithLifecycle()

    val isSelf = userId == activeUserId
    val profile = if (isSelf) myProfile else profilesMap[userId] ?: Profile(
        id = userId,
        userId = userId,
        username = "creator",
        displayName = "Creator",
    )
    val userStoryGroup = storyGroups.firstOrNull { it.authorId == userId }
    val isFollowing = userId in followingIds

    val allPosts = (postsState as? UiState.Success)?.data.orEmpty()
    val userPosts = remember(allPosts, userId) { allPosts.filter { it.authorId == userId } }
    val savedPosts = remember(allPosts, savedPostIds) { allPosts.filter { it.id in savedPostIds } }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditSheet by remember { mutableStateOf(false) }
    var followSheetMode by remember { mutableStateOf<String?>(null) } // "followers" | "following"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (showBackButton) 4.dp else 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBackButton) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            Text(
                text = "@${profile.username}",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isSelf) {
                if (viewModel.isCloudMode) {
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("profile_sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Logout,
                            contentDescription = stringResource(R.string.profile_sign_out),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                } else {
                    TextButton(
                        onClick = onOpenAccounts,
                        modifier = Modifier.testTag("profile_manage_accounts_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.account_manage),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = PrismCoral,
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "profile_info") {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.clickable(enabled = userStoryGroup != null) {
                                userStoryGroup?.let(onOpenStory)
                            }
                        ) {
                            PrismAvatar(
                                displayName = profile.displayName,
                                avatarData = profile.avatarData,
                                avatarUrl = profile.avatarUrl,
                                size = 78.dp,
                                hasActiveStory = userStoryGroup != null,
                                hasUnseenStory = userStoryGroup?.hasUnseen == true,
                            )
                        }
                        Spacer(Modifier.width(18.dp))
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            StatBlock(
                                count = userPosts.size.toLong(),
                                label = stringResource(R.string.profile_posts),
                                onClick = {},
                            )
                            StatBlock(
                                count = profile.followersCount,
                                label = stringResource(R.string.profile_followers),
                                onClick = { followSheetMode = "followers" },
                            )
                            StatBlock(
                                count = profile.followingCount,
                                label = stringResource(R.string.profile_following),
                                onClick = { followSheetMode = "following" },
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (profile.bio.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = profile.bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    if (isSelf) {
                        OutlinedButton(
                            onClick = { showEditSheet = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("edit_profile_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.profile_edit),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PrismFollowButton(
                                isFollowing = isFollowing,
                                onClick = { viewModel.toggleFollow(userId) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_follow_button"),
                            )
                            OutlinedButton(
                                onClick = { onMessageUser(profile) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_message_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onBackground,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_message),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (isSelf) {
                item(key = "profile_tabs") {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = PrismCoral,
                            )
                        },
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Outlined.GridOn, contentDescription = stringResource(R.string.profile_tab_grid)) },
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = { Icon(Icons.Outlined.BookmarkBorder, contentDescription = stringResource(R.string.profile_tab_saved)) },
                        )
                    }
                }
            } else {
                item {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            val gridPosts = if (isSelf && selectedTab == 1) savedPosts else userPosts
            if (gridPosts.isEmpty()) {
                item {
                    Text(
                        text = stringResource(
                            if (isSelf && selectedTab == 1) R.string.profile_no_saved
                            else R.string.profile_no_posts
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                    )
                }
            } else {
                val rows = gridPosts.chunked(3)
                items(rows.size, key = { "profile_grid_$selectedTab$it" }) { idx ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        rows[idx].forEach { post ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clickable { onOpenPost(post) },
                            ) {
                                PrismMediaImage(
                                    mediaData = post.mediaData,
                                    mediaUrl = post.mediaUrl,
                                    contentDescription = post.caption.ifBlank { "Profile post" },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (post.mediaType == "video") {
                                    VideoBadgeOverlay(
                                        durationMs = 0L,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp),
                                    )
                                }
                            }
                        }
                        repeat(3 - rows[idx].size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showEditSheet) {
        EditProfileSheet(
            profile = profile,
            viewModel = viewModel,
            onDismiss = { showEditSheet = false },
        )
    }

    followSheetMode?.let { mode ->
        val listIds = if (mode == "followers") {
            followsList.filter { it.followingId == userId }.map { it.followerId }.toSet()
        } else {
            followsList.filter { it.followerId == userId }.map { it.followingId }.toSet()
        }
        val people = listIds.mapNotNull { profilesMap[it] }
        ModalBottomSheet(
            onDismissRequest = { followSheetMode = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text(
                    text = stringResource(
                        if (mode == "followers") R.string.profile_followers
                        else R.string.profile_following
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
                if (people.isEmpty()) {
                    Text(
                        text = "Nothing here yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                } else {
                    LazyColumn {
                        items(people, key = { it.userId }) { person ->
                            CreatorRow(
                                profile = person,
                                isSelf = person.userId == activeUserId,
                                isFollowing = person.userId in followingIds,
                                onOpenProfile = {
                                    followSheetMode = null
                                    onOpenProfile(person.userId)
                                },
                                onToggleFollow = { viewModel.toggleFollow(person.userId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBlock(
    count: Long,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = formatCompactCount(count),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileSheet(
    profile: Profile,
    viewModel: PrismViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var displayName by remember { mutableStateOf(profile.displayName) }
    var username by remember { mutableStateOf(profile.username) }
    var bio by remember { mutableStateOf(profile.bio) }
    var avatarData by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = MediaCodecUtil.encodeAvatarUri(context, uri)
                if (encoded != null) avatarData = encoded
                else viewModel.showToast("Could not load image")
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.profile_edit),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(14.dp))
            PrismAvatar(
                displayName = displayName.ifBlank { "P" },
                avatarData = avatarData ?: profile.avatarData,
                avatarUrl = if (avatarData != null) "" else profile.avatarUrl,
                size = 76.dp,
            )
            TextButton(
                onClick = {
                    avatarPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
            ) {
                Text(stringResource(R.string.profile_change_photo), color = PrismCoral)
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { if (it.length <= 60) displayName = it },
                label = { Text(stringResource(R.string.profile_display_name)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrismCoral),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { if (it.length <= 30) username = it.lowercase() },
                label = { Text(stringResource(R.string.profile_username)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrismCoral),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = bio,
                onValueChange = { if (it.length <= 220) bio = it },
                label = { Text(stringResource(R.string.profile_bio)) },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrismCoral),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            PrismGradientButton(
                text = stringResource(R.string.profile_save_changes),
                enabled = !isBusy && displayName.isNotBlank() && username.trim().length >= 2,
                onClick = {
                    viewModel.updateProfile(
                        displayName = displayName,
                        username = username,
                        bio = bio,
                        avatarData = avatarData,
                        onSuccess = onDismiss,
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag("save_profile_button"),
            )
            Spacer(Modifier.height(22.dp))
        }
    }
}
