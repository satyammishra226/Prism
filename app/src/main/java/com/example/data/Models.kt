package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class Profile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarData: String = "",
    val avatarUrl: String = "",
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val postsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Follow(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val followingId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val authorAvatarData: String = "",
    val authorAvatarUrl: String = "",
    val mediaType: String = "photo", // "photo" | "video"
    val mediaData: String = "",
    val mediaUrl: String = "",
    val videoLocalUri: String = "",
    val aspectRatio: Double = 1.0,
    val caption: String = "",
    val location: String = "",
    val durationMs: Long = 0L,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Comment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorAvatarData: String = "",
    val authorAvatarUrl: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val authorAvatarData: String = "",
    val authorAvatarUrl: String = "",
    val mediaType: String = "photo", // "photo" | "video" | "text"
    val mediaData: String = "",
    val mediaUrl: String = "",
    val videoLocalUri: String = "",
    val caption: String = "",
    val bgPalette: Long = 0L,
    val durationMs: Long = 0L,
    val viewCount: Long = 0L,
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val userAId: String = "",
    val userAName: String = "",
    val userAUsername: String = "",
    val userAAvatarData: String = "",
    val userAAvatarUrl: String = "",
    val userBId: String = "",
    val userBName: String = "",
    val userBUsername: String = "",
    val userBAvatarData: String = "",
    val userBAvatarUrl: String = "",
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageType: String = "text", // "text" | "story_reply" | "photo"
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val unreadBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Message(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val participantIds: List<String> = emptyList(),
    val senderId: String = "",
    val text: String = "",
    val messageType: String = "text", // "text" | "story_reply" | "photo"
    val mediaData: String = "",
    val storyId: String = "",
    val storyPreview: String = "",
    val storyAuthorUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedPost(
    @DocumentId val id: String = "",
    val postId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class StoryGroup(
    val authorId: String,
    val authorUsername: String,
    val authorDisplayName: String,
    val authorAvatarData: String,
    val authorAvatarUrl: String,
    val stories: List<Story>,
    val hasUnseen: Boolean,
)

data class PeerInfo(
    val userId: String,
    val displayName: String,
    val username: String,
    val avatarData: String,
    val avatarUrl: String,
)

fun Conversation.peerFor(currentUserId: String): PeerInfo =
    if (userAId == currentUserId) {
        PeerInfo(userBId, userBName, userBUsername, userBAvatarData, userBAvatarUrl)
    } else {
        PeerInfo(userAId, userAName, userAUsername, userAAvatarData, userAAvatarUrl)
    }
