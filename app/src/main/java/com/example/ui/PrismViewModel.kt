package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Comment
import com.example.data.Conversation
import com.example.data.Follow
import com.example.data.LocalPrismStore
import com.example.data.Message
import com.example.data.Post
import com.example.data.PrismRepository
import com.example.data.Profile
import com.example.data.Story
import com.example.data.StoryGroup
import com.example.data.UiState
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PrismViewModel(
    private val repository: PrismRepository?,
    private val currentUser: FirebaseUser?,
    private val localStore: LocalPrismStore,
) : ViewModel() {
    val isCloudMode: Boolean = currentUser != null && repository != null

    val activeUserIdFlow: StateFlow<String> = if (isCloudMode) {
        MutableStateFlow(currentUser!!.uid).asStateFlow()
    } else {
        localStore.state
            .map { it.activeUserId }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                localStore.activeUserId,
            )
    }

    val currentUserId: String
        get() = if (isCloudMode) currentUser!!.uid else localStore.activeUserId

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _seenStoryIds = MutableStateFlow<Set<String>>(emptySet())
    val seenStoryIds: StateFlow<Set<String>> = _seenStoryIds.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val profilesState: StateFlow<UiState<List<Profile>>> = if (isCloudMode) {
        repository!!.observeProfiles().asUiState("profiles")
    } else {
        localStore.state
            .map<_, UiState<List<Profile>>> { snap ->
                UiState.Success(snap.profiles.sortedByDescending { it.followersCount })
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
    }

    val postsState: StateFlow<UiState<List<Post>>> = if (isCloudMode) {
        repository!!.observePosts().asUiState("posts")
    } else {
        localStore.state
            .map<_, UiState<List<Post>>> { snap ->
                UiState.Success(snap.posts.sortedByDescending { it.createdAt ?: Timestamp(0, 0) })
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
    }

    val storiesState: StateFlow<UiState<List<Story>>> = if (isCloudMode) {
        repository!!.observeStories().asUiState("stories")
    } else {
        localStore.state
            .map<_, UiState<List<Story>>> { snap ->
                val now = System.currentTimeMillis()
                UiState.Success(
                    snap.stories
                        .filter { it.expiresAtMs > now }
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
    }

    val followsList: StateFlow<List<Follow>> = if (isCloudMode) {
        repository!!.observeFollows().catchFirestoreEmpty(emptyList(), "follows")
    } else {
        localStore.state
            .map { it.follows }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
    }

    val savedPostIds: StateFlow<Set<String>> = if (isCloudMode) {
        repository!!.observeSavedPostIds(currentUser!!.uid).catchFirestoreEmpty(emptySet(), "saved")
    } else {
        localStore.state
            .map { it.savedByUser[it.activeUserId].orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())
    }

    val conversationsState: StateFlow<UiState<List<Conversation>>> = if (isCloudMode) {
        repository!!.observeConversations(currentUser!!.uid).asUiState("conversations")
    } else {
        localStore.state
            .map<_, UiState<List<Conversation>>> { snap ->
                UiState.Success(
                    snap.conversations
                        .filter { snap.activeUserId in it.participantIds }
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
    }

    val profilesMap: StateFlow<Map<String, Profile>> = profilesState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.associateBy { it.userId }
                else -> emptyMap()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    val myProfile: StateFlow<Profile> = combine(profilesMap, activeUserIdFlow) { map, uid ->
        map[uid] ?: Profile(
            id = uid,
            userId = uid,
            username = (currentUser?.displayName ?: "creator")
                .lowercase()
                .replace(Regex("[^a-z0-9._]"), "")
                .ifBlank { "creator" }
                .take(20),
            displayName = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Creator",
            avatarUrl = currentUser?.photoUrl?.toString().orEmpty(),
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        Profile(
            id = currentUserId,
            userId = currentUserId,
            username = "creator",
            displayName = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Creator",
            avatarUrl = currentUser?.photoUrl?.toString().orEmpty(),
        ),
    )

    val followingIds: StateFlow<Set<String>> = combine(followsList, activeUserIdFlow) { list, uid ->
        list.filter { it.followerId == uid }.map { it.followingId }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    val unreadMessagesCount: StateFlow<Int> = combine(
        conversationsState,
        activeUserIdFlow,
    ) { state, uid ->
        if (state is UiState.Success) {
            state.data.count { uid in it.unreadBy }
        } else {
            0
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    val storyGroups: StateFlow<List<StoryGroup>> = combine(
        storiesState,
        followingIds,
        _seenStoryIds,
        profilesMap,
        activeUserIdFlow,
    ) { state, following, seen, profiles, uid ->
        if (state !is UiState.Success) return@combine emptyList()
        state.data
            .groupBy { it.authorId }
            .map { (authorId, authorStories) ->
                val latestProfile = profiles[authorId]
                val first = authorStories.first()
                StoryGroup(
                    authorId = authorId,
                    authorUsername = latestProfile?.username?.ifBlank { first.authorUsername }
                        ?: first.authorUsername,
                    authorDisplayName = latestProfile?.displayName?.ifBlank { first.authorDisplayName }
                        ?: first.authorDisplayName,
                    authorAvatarData = latestProfile?.avatarData?.ifBlank { first.authorAvatarData }
                        ?: first.authorAvatarData,
                    authorAvatarUrl = latestProfile?.avatarUrl?.ifBlank { first.authorAvatarUrl }
                        ?: first.authorAvatarUrl,
                    stories = authorStories,
                    hasUnseen = authorStories.any { it.id !in seen },
                )
            }
            .sortedWith(
                compareByDescending<StoryGroup> { it.authorId == uid }
                    .thenByDescending { it.hasUnseen }
                    .thenByDescending { it.authorId in following }
            )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        if (isCloudMode) {
            viewModelScope.launch {
                repository!!.ensureProfileExists(currentUser!!)
                    .onFailure { Log.w(TAG, "Profile bootstrap failed", it) }
            }
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun createLocalAccount(
        displayName: String,
        username: String,
        bio: String,
        avatarData: String = "",
        onSuccess: (Profile) -> Unit = {},
    ) {
        if (isCloudMode) return
        viewModelScope.launch {
            _isBusy.value = true
            localStore.createLocalAccount(displayName, username, bio, avatarData)
                .onSuccess {
                    showToast("Created @${it.username}")
                    onSuccess(it)
                }
                .onFailure { showToast(it.localizedMessage ?: "Couldn't create account") }
            _isBusy.value = false
        }
    }

    fun switchLocalAccount(userId: String) {
        if (isCloudMode) return
        viewModelScope.launch {
            localStore.switchLocalAccount(userId)
            val name = profilesMap.value[userId]?.username ?: "account"
            showToast("Switched to @$name")
        }
    }

    fun observePostLikes(postId: String): Flow<UiState<Set<String>>> = if (isCloudMode) {
        repository!!.observePostLikes(postId)
            .map<Set<String>, UiState<Set<String>>> { UiState.Success(it) }
            .catch { error -> handleFlowError(error, "postLikes/$postId")?.let { emit(it) } }
    } else {
        localStore.state.map { UiState.Success(it.postLikes[postId].orEmpty()) }
    }

    fun observeComments(postId: String): Flow<UiState<List<Comment>>> = if (isCloudMode) {
        repository!!.observeComments(postId)
            .map<List<Comment>, UiState<List<Comment>>> { UiState.Success(it) }
            .catch { error -> handleFlowError(error, "comments/$postId")?.let { emit(it) } }
    } else {
        localStore.state.map {
            UiState.Success(
                it.comments[postId].orEmpty().sortedBy { c -> c.createdAt ?: Timestamp(0, 0) }
            )
        }
    }

    fun observeMessages(conversationId: String): Flow<UiState<List<Message>>> = if (isCloudMode) {
        repository!!.observeMessages(conversationId, currentUser!!.uid)
            .map<List<Message>, UiState<List<Message>>> { UiState.Success(it) }
            .catch { error -> handleFlowError(error, "messages/$conversationId")?.let { emit(it) } }
    } else {
        activeUserIdFlow.flatMapLatest {
            localStore.state.map { snap ->
                UiState.Success(
                    snap.messages[conversationId].orEmpty()
                        .sortedBy { m -> m.createdAt ?: Timestamp(0, 0) }
                )
            }
        }
    }

    fun toggleFollow(targetUserId: String) {
        if (targetUserId == currentUserId) return
        val currentlyFollowing = targetUserId in followingIds.value
        viewModelScope.launch {
            if (isCloudMode) {
                repository!!.toggleFollow(targetUserId, currentlyFollowing)
                    .onFailure { showToast(it.localizedMessage ?: "Couldn't update follow status") }
            } else {
                localStore.toggleFollow(targetUserId)
                    .onFailure { showToast(it.localizedMessage ?: "Couldn't update follow status") }
            }
        }
    }

    fun toggleLike(postId: String, currentlyLiked: Boolean) {
        viewModelScope.launch {
            if (isCloudMode) {
                repository!!.toggleLike(postId, currentlyLiked)
                    .onFailure { showToast(it.localizedMessage ?: "Couldn't update like") }
            } else {
                localStore.toggleLike(postId)
            }
        }
    }

    fun toggleSavePost(postId: String) {
        val saved = postId in savedPostIds.value
        viewModelScope.launch {
            if (isCloudMode) {
                repository!!.toggleSavePost(postId, saved)
                    .onSuccess { showToast(if (saved) "Removed from saved" else "Saved to profile") }
                    .onFailure { showToast(it.localizedMessage ?: "Couldn't save post") }
            } else {
                localStore.toggleSavePost(postId)
                    .onSuccess { nowSaved ->
                        showToast(if (nowSaved) "Saved to profile" else "Removed from saved")
                    }
            }
        }
    }

    fun addComment(postId: String, text: String, onComplete: () -> Unit = {}) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val result = if (isCloudMode) {
                repository!!.addComment(postId, myProfile.value, text)
            } else {
                localStore.addComment(postId, myProfile.value, text)
            }
            result
                .onSuccess { onComplete() }
                .onFailure { showToast(it.localizedMessage ?: "Couldn't post comment") }
        }
    }

    fun deleteComment(postId: String, commentId: String) {
        viewModelScope.launch {
            val result = if (isCloudMode) {
                repository!!.deleteComment(postId, commentId)
            } else {
                localStore.deleteComment(postId, commentId)
            }
            result.onFailure { showToast(it.localizedMessage ?: "Couldn't delete comment") }
        }
    }

    fun createPost(
        mediaType: String,
        mediaData: String,
        mediaUrl: String,
        videoLocalUri: String,
        aspectRatio: Double,
        caption: String,
        location: String,
        durationMs: Long,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (isCloudMode) {
                repository!!.createPost(
                    author = myProfile.value,
                    mediaType = mediaType,
                    mediaData = mediaData,
                    mediaUrl = mediaUrl,
                    videoLocalUri = videoLocalUri,
                    aspectRatio = aspectRatio,
                    caption = caption,
                    location = location,
                    durationMs = durationMs,
                )
            } else {
                localStore.createPost(
                    author = myProfile.value,
                    mediaType = mediaType,
                    mediaData = mediaData,
                    mediaUrl = mediaUrl,
                    videoLocalUri = videoLocalUri,
                    aspectRatio = aspectRatio,
                    caption = caption,
                    location = location,
                    durationMs = durationMs,
                )
            }
            result.onSuccess {
                showToast("Post shared")
                onSuccess()
            }.onFailure {
                showToast(it.localizedMessage ?: "Couldn't share post")
            }
            _isBusy.value = false
        }
    }

    fun deletePost(postId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = if (isCloudMode) {
                repository!!.deletePost(postId)
            } else {
                localStore.deletePost(postId)
            }
            result
                .onSuccess {
                    showToast("Post deleted")
                    onSuccess()
                }
                .onFailure { showToast(it.localizedMessage ?: "Couldn't delete post") }
        }
    }

    fun createStory(
        mediaType: String,
        mediaData: String,
        mediaUrl: String,
        videoLocalUri: String,
        caption: String,
        bgPalette: Long,
        durationMs: Long,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (isCloudMode) {
                repository!!.createStory(
                    author = myProfile.value,
                    mediaType = mediaType,
                    mediaData = mediaData,
                    mediaUrl = mediaUrl,
                    videoLocalUri = videoLocalUri,
                    caption = caption,
                    bgPalette = bgPalette,
                    durationMs = durationMs,
                )
            } else {
                localStore.createStory(
                    author = myProfile.value,
                    mediaType = mediaType,
                    mediaData = mediaData,
                    mediaUrl = mediaUrl,
                    videoLocalUri = videoLocalUri,
                    caption = caption,
                    bgPalette = bgPalette,
                    durationMs = durationMs,
                )
            }
            result.onSuccess {
                showToast("Story posted for 24h")
                onSuccess()
            }.onFailure {
                showToast(it.localizedMessage ?: "Couldn't post story")
            }
            _isBusy.value = false
        }
    }

    fun markStoryViewed(storyId: String) {
        _seenStoryIds.update { it + storyId }
        viewModelScope.launch {
            if (isCloudMode) repository!!.markStoryViewed(storyId)
            else localStore.markStoryViewed(storyId)
        }
    }

    fun deleteStory(storyId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = if (isCloudMode) repository!!.deleteStory(storyId)
            else localStore.deleteStory(storyId)
            result
                .onSuccess {
                    showToast("Story removed")
                    onSuccess()
                }
                .onFailure { showToast(it.localizedMessage ?: "Couldn't delete story") }
        }
    }

    fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarData: String?,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (isCloudMode) {
                repository!!.updateProfile(displayName, username, bio, avatarData)
            } else {
                localStore.updateProfile(displayName, username, bio, avatarData)
            }
            result
                .onSuccess {
                    showToast("Profile updated")
                    onSuccess()
                }
                .onFailure { showToast(it.localizedMessage ?: "Couldn't update profile") }
            _isBusy.value = false
        }
    }

    fun sendMessage(
        recipient: Profile,
        text: String,
        messageType: String = "text",
        mediaData: String = "",
        storyId: String = "",
        storyPreview: String = "",
        storyAuthorUsername: String = "",
        onSuccess: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = if (isCloudMode) {
                repository!!.sendMessage(
                    sender = myProfile.value,
                    recipient = recipient,
                    text = text,
                    messageType = messageType,
                    mediaData = mediaData,
                    storyId = storyId,
                    storyPreview = storyPreview,
                    storyAuthorUsername = storyAuthorUsername,
                )
            } else {
                localStore.sendMessage(
                    sender = myProfile.value,
                    recipient = recipient,
                    text = text,
                    messageType = messageType,
                    mediaData = mediaData,
                    storyId = storyId,
                    storyPreview = storyPreview,
                    storyAuthorUsername = storyAuthorUsername,
                )
            }
            result
                .onSuccess { cid -> onSuccess(cid) }
                .onFailure { showToast(it.localizedMessage ?: "Couldn't send message") }
        }
    }

    fun markConversationRead(conversationId: String) {
        viewModelScope.launch {
            if (isCloudMode) repository!!.markConversationRead(conversationId)
            else localStore.markConversationRead(conversationId)
        }
    }

    private fun <T> Flow<T>.asUiState(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error -> handleFlowError(error, label)?.let { emit(it) } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    private fun <T> Flow<T>.catchFirestoreEmpty(fallback: T, label: String): StateFlow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing $label", firestoreError ?: error)
            emit(fallback)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = fallback,
        )

    private fun handleFlowError(error: Throwable, label: String): UiState.Error? {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        return UiState.Error(rootError.message ?: "Unable to sync $label")
    }

    private companion object {
        const val TAG = "PrismViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
