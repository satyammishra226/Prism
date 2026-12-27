package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.Post
import com.example.data.Profile
import com.example.data.UiState
import com.example.ui.PrismViewModel
import com.example.ui.components.PrismAvatar
import com.example.ui.components.PrismFollowButton
import com.example.ui.components.PrismMediaImage
import com.example.ui.components.VideoBadgeOverlay
import com.example.ui.theme.PrismCoral

@Composable
fun ExploreScreen(
    viewModel: PrismViewModel,
    onOpenProfile: (String) -> Unit,
    onOpenPost: (Post) -> Unit,
) {
    val profilesState by viewModel.profilesState.collectAsStateWithLifecycle()
    val postsState by viewModel.postsState.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val activeUserId by viewModel.activeUserIdFlow.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }

    val cleanQuery = query.trim().lowercase()

    val filteredProfiles = remember(profilesState, cleanQuery, activeUserId) {
        val all = (profilesState as? UiState.Success)?.data.orEmpty()
        if (cleanQuery.isBlank()) all.filter { it.userId != activeUserId }.take(12)
        else all.filter {
            it.username.lowercase().contains(cleanQuery) ||
                it.displayName.lowercase().contains(cleanQuery)
        }
    }

    val filteredPosts = remember(postsState, cleanQuery) {
        val all = (postsState as? UiState.Success)?.data.orEmpty()
        if (cleanQuery.isBlank()) all
        else all.filter {
            it.caption.lowercase().contains(cleanQuery) ||
                it.location.lowercase().contains(cleanQuery) ||
                it.authorUsername.lowercase().contains(cleanQuery)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.explore_search_placeholder)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PrismCoral,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("explore_search_input"),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (filteredProfiles.isNotEmpty()) {
                item(key = "creators_header") {
                    Text(
                        text = stringResource(R.string.explore_creators),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(filteredProfiles, key = { it.userId }) { profile ->
                    CreatorRow(
                        profile = profile,
                        isSelf = profile.userId == activeUserId,
                        isFollowing = profile.userId in followingIds,
                        onOpenProfile = { onOpenProfile(profile.userId) },
                        onToggleFollow = { viewModel.toggleFollow(profile.userId) },
                    )
                }
            }

            item(key = "discover_header") {
                Text(
                    text = stringResource(R.string.explore_discover),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            when (postsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = PrismCoral)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = (postsState as UiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                is UiState.Success -> {
                    if (filteredPosts.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.explore_no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                            )
                        }
                    } else {
                        val rows = filteredPosts.chunked(3)
                        items(rows.size, key = { "grid_$it" }) { rowIndex ->
                            val rowPosts = rows[rowIndex]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                rowPosts.forEach { post ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clickable { onOpenPost(post) },
                                    ) {
                                        PrismMediaImage(
                                            mediaData = post.mediaData,
                                            mediaUrl = post.mediaUrl,
                                            contentDescription = post.caption.ifBlank { "Explore post" },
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
                                repeat(3 - rowPosts.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreatorRow(
    profile: Profile,
    isSelf: Boolean,
    isFollowing: Boolean,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenProfile)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrismAvatar(
            displayName = profile.displayName,
            avatarData = profile.avatarData,
            avatarUrl = profile.avatarUrl,
            size = 46.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = profile.username,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = profile.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!isSelf) {
            PrismFollowButton(
                isFollowing = isFollowing,
                onClick = onToggleFollow,
            )
        }
    }
}
