package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class PrismRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- Observers ---

    fun observeProfiles(): Flow<List<Profile>> =
        db.collection("profiles")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Profile::class.java, estimate)
                    .sortedByDescending { it.followersCount }
            }
            .catchFirestore("profiles", OperationType.LIST)

    fun observeProfile(userId: String): Flow<Profile?> =
        db.collection("profiles").document(userId)
            .snapshots()
            .map { snapshot -> snapshot.toObject(Profile::class.java, estimate) }
            .catchFirestore("profiles/$userId", OperationType.GET)

    fun observePosts(): Flow<List<Post>> =
        db.collection("posts")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Post::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catchFirestore("posts", OperationType.LIST)

    fun observeStories(): Flow<List<Story>> =
        db.collection("stories")
            .snapshots()
            .map { snapshot ->
                val now = System.currentTimeMillis()
                snapshot.toObjects(Story::class.java, estimate)
                    .filter { it.expiresAtMs > now }
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catchFirestore("stories", OperationType.LIST)

    fun observeFollows(): Flow<List<Follow>> =
        db.collection("follows")
            .snapshots()
            .map { snapshot -> snapshot.toObjects(Follow::class.java, estimate) }
            .catchFirestore("follows", OperationType.LIST)

    fun observePostLikes(postId: String): Flow<Set<String>> =
        db.collection("posts").document(postId).collection("likes")
            .snapshots()
            .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
            .catchFirestore("posts/$postId/likes", OperationType.LIST)

    fun observeComments(postId: String): Flow<List<Comment>> =
        db.collection("posts").document(postId).collection("comments")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Comment::class.java, estimate)
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catchFirestore("posts/$postId/comments", OperationType.LIST)

    fun observeStoryViewers(storyId: String): Flow<Set<String>> =
        db.collection("stories").document(storyId).collection("views")
            .snapshots()
            .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
            .catchFirestore("stories/$storyId/views", OperationType.LIST)

    fun observeConversations(currentUserId: String): Flow<List<Conversation>> =
        db.collection("conversations")
            .whereArrayContains("participantIds", currentUserId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Conversation::class.java, estimate)
                    .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
            }
            .catchFirestore("conversations", OperationType.LIST)

    fun observeMessages(conversationId: String, currentUserId: String): Flow<List<Message>> =
        db.collection("conversations").document(conversationId).collection("messages")
            .whereArrayContains("participantIds", currentUserId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Message::class.java, estimate)
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catchFirestore("conversations/$conversationId/messages", OperationType.LIST)

    fun observeSavedPostIds(currentUserId: String): Flow<Set<String>> =
        db.collection("users").document(currentUserId).collection("saved")
            .snapshots()
            .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
            .catchFirestore("users/$currentUserId/saved", OperationType.LIST)

    // --- Profile ---

    suspend fun ensureProfileExists(user: FirebaseUser): Result<Unit> =
        runRepoWrite(OperationType.CREATE, "profiles/${user.uid}") {
            val uid = requireUserId()
            check(uid == user.uid) { "Authenticated user mismatch" }
            val ref = db.collection("profiles").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val rawName = user.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: "Creator"
                val displayName = rawName.take(60)
                val baseHandle = rawName
                    .lowercase(Locale.US)
                    .replace(Regex("[^a-z0-9._]"), "")
                    .ifBlank { "prism" }
                val suffix = uid.take(4).lowercase(Locale.US)
                val username = (baseHandle.take(24) + suffix).take(30).padEnd(2, 'x')
                val avatarUrl = user.photoUrl?.toString()?.take(1000).orEmpty()

                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("username", username)
                    put("displayName", displayName)
                    put("bio", "")
                    if (avatarUrl.isNotBlank()) put("avatarUrl", avatarUrl)
                    put("followersCount", 0L)
                    put("followingCount", 0L)
                    put("postsCount", 0L)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.set(payload).await()
            }
        }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarData: String? = null,
    ): Result<Unit> = runRepoWrite(OperationType.UPDATE, "profiles/${auth.currentUser?.uid}") {
        val uid = requireUserId()
        val cleanName = displayName.trim()
        val cleanUsername = username.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9._]"), "")
        val cleanBio = bio.trim()
        require(cleanName.length in 1..60) { "Display name must be 1–60 characters" }
        require(cleanUsername.length in 2..30) { "Username must be 2–30 letters or numbers" }
        require(cleanBio.length <= 220) { "Bio must be under 220 characters" }

        val updates = mutableMapOf<String, Any>(
            "displayName" to cleanName,
            "username" to cleanUsername,
            "bio" to cleanBio,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (avatarData != null) {
            require(avatarData.length <= 220_000) { "Avatar image is too large" }
            updates["avatarData"] = avatarData
        }
        db.collection("profiles").document(uid).update(updates).await()
    }

    // --- Follows (Atomic Batch) ---

    suspend fun toggleFollow(targetUserId: String, currentlyFollowing: Boolean): Result<Unit> =
        runRepoWrite(OperationType.WRITE, "follows/${auth.currentUser?.uid}_$targetUserId") {
            val uid = requireUserId()
            require(targetUserId.isNotBlank() && targetUserId != uid) { "Cannot follow yourself" }
            val followRef = db.collection("follows").document(followDocId(uid, targetUserId))
            val targetProfileRef = db.collection("profiles").document(targetUserId)
            val myProfileRef = db.collection("profiles").document(uid)

            val batch = db.batch()
            if (currentlyFollowing) {
                batch.delete(followRef)
                batch.update(
                    targetProfileRef,
                    mapOf(
                        "followersCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.update(
                    myProfileRef,
                    mapOf(
                        "followingCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            } else {
                batch.set(
                    followRef,
                    mapOf(
                        "followerId" to uid,
                        "followingId" to targetUserId,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.update(
                    targetProfileRef,
                    mapOf(
                        "followersCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.update(
                    myProfileRef,
                    mapOf(
                        "followingCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.commit().await()
        }

    // --- Posts ---

    suspend fun createPost(
        author: Profile,
        mediaType: String,
        mediaData: String,
        mediaUrl: String,
        videoLocalUri: String,
        aspectRatio: Double,
        caption: String,
        location: String,
        durationMs: Long,
    ): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Please sign in first."))
        val postRef = db.collection("posts").document()
        return try {
            require(mediaType in listOf("photo", "video")) { "Invalid media type" }
            require(mediaData.isNotBlank() || mediaUrl.isNotBlank()) { "Please choose a photo or video" }
            require(mediaData.length <= 480_000) { "Media exceeds cloud size limit" }
            val cleanCaption = caption.trim().take(2200)
            val cleanLocation = location.trim().take(100)
            val safeAspect = aspectRatio.coerceIn(0.5, 2.5)
            val safeUrl = mediaUrl.trim().take(1000)

            val payload = buildMap<String, Any> {
                put("authorId", uid)
                put("authorUsername", author.username.ifBlank { "creator" }.take(30))
                put("authorDisplayName", author.displayName.ifBlank { "Creator" }.take(60))
                if (author.avatarData.isNotBlank()) put("authorAvatarData", author.avatarData)
                if (author.avatarUrl.isNotBlank()) put("authorAvatarUrl", author.avatarUrl)
                put("mediaType", mediaType)
                if (mediaData.isNotBlank()) put("mediaData", mediaData)
                if (safeUrl.isNotBlank()) put("mediaUrl", safeUrl)
                if (videoLocalUri.isNotBlank()) put("videoLocalUri", videoLocalUri.take(1000))
                put("aspectRatio", safeAspect)
                put("caption", cleanCaption)
                if (cleanLocation.isNotBlank()) put("location", cleanLocation)
                if (durationMs > 0L) put("durationMs", durationMs.coerceAtMost(3_600_000L))
                put("likesCount", 0L)
                put("commentsCount", 0L)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val batch = db.batch()
            batch.set(postRef, payload)
            batch.update(
                db.collection("profiles").document(uid),
                mapOf(
                    "postsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(postRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, postRef.path)
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> =
        runRepoWrite(OperationType.DELETE, "posts/$postId") {
            val uid = requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("posts").document(postId))
            batch.update(
                db.collection("profiles").document(uid),
                mapOf(
                    "postsCount" to FieldValue.increment(-1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
        }

    suspend fun toggleLike(postId: String, currentlyLiked: Boolean): Result<Unit> =
        runRepoWrite(OperationType.WRITE, "posts/$postId/likes/${auth.currentUser?.uid}") {
            val uid = requireUserId()
            val postRef = db.collection("posts").document(postId)
            val likeRef = postRef.collection("likes").document(uid)
            val batch = db.batch()
            if (currentlyLiked) {
                batch.delete(likeRef)
                batch.update(
                    postRef,
                    mapOf(
                        "likesCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.update(
                    postRef,
                    mapOf(
                        "likesCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.commit().await()
        }

    suspend fun addComment(postId: String, author: Profile, text: String): Result<Unit> =
        runRepoWrite(OperationType.CREATE, "posts/$postId/comments") {
            val uid = requireUserId()
            val cleanText = text.trim()
            require(cleanText.length in 1..500) { "Comment must be 1–500 characters" }

            val postRef = db.collection("posts").document(postId)
            val commentRef = postRef.collection("comments").document()
            val payload = buildMap<String, Any> {
                put("postId", postId)
                put("authorId", uid)
                put("authorUsername", author.username.ifBlank { "creator" }.take(30))
                if (author.avatarData.isNotBlank()) put("authorAvatarData", author.avatarData)
                if (author.avatarUrl.isNotBlank()) put("authorAvatarUrl", author.avatarUrl)
                put("text", cleanText)
                put("createdAt", FieldValue.serverTimestamp())
            }
            val batch = db.batch()
            batch.set(commentRef, payload)
            batch.update(
                postRef,
                mapOf(
                    "commentsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
        }

    suspend fun deleteComment(postId: String, commentId: String): Result<Unit> =
        runRepoWrite(OperationType.DELETE, "posts/$postId/comments/$commentId") {
            requireUserId()
            val postRef = db.collection("posts").document(postId)
            val batch = db.batch()
            batch.delete(postRef.collection("comments").document(commentId))
            batch.update(
                postRef,
                mapOf(
                    "commentsCount" to FieldValue.increment(-1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
        }

    suspend fun toggleSavePost(postId: String, currentlySaved: Boolean): Result<Unit> =
        runRepoWrite(OperationType.WRITE, "users/${auth.currentUser?.uid}/saved/$postId") {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("saved").document(postId)
            if (currentlySaved) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "postId" to postId,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
        }

    // --- Stories ---

    suspend fun createStory(
        author: Profile,
        mediaType: String,
        mediaData: String,
        mediaUrl: String,
        videoLocalUri: String,
        caption: String,
        bgPalette: Long,
        durationMs: Long,
    ): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Please sign in first."))
        val storyRef = db.collection("stories").document()
        return try {
            require(mediaType in listOf("photo", "video", "text")) { "Invalid story type" }
            val cleanCaption = caption.trim().take(280)
            if (mediaType == "text") {
                require(cleanCaption.isNotBlank()) { "Please write something for your story" }
            } else {
                require(mediaData.isNotBlank() || mediaUrl.isNotBlank()) { "Please choose media" }
            }
            require(mediaData.length <= 480_000) { "Story media is too large" }

            val payload = buildMap<String, Any> {
                put("authorId", uid)
                put("authorUsername", author.username.ifBlank { "creator" }.take(30))
                put("authorDisplayName", author.displayName.ifBlank { "Creator" }.take(60))
                if (author.avatarData.isNotBlank()) put("authorAvatarData", author.avatarData)
                if (author.avatarUrl.isNotBlank()) put("authorAvatarUrl", author.avatarUrl)
                put("mediaType", mediaType)
                if (mediaData.isNotBlank()) put("mediaData", mediaData)
                if (mediaUrl.isNotBlank()) put("mediaUrl", mediaUrl.trim().take(1000))
                if (videoLocalUri.isNotBlank()) put("videoLocalUri", videoLocalUri.take(1000))
                if (cleanCaption.isNotBlank()) put("caption", cleanCaption)
                put("bgPalette", bgPalette.coerceIn(0L, 5L))
                if (durationMs > 0L) put("durationMs", durationMs.coerceAtMost(60_000L))
                put("viewCount", 0L)
                put("expiresAtMs", System.currentTimeMillis() + 86_400_000L)
                put("createdAt", FieldValue.serverTimestamp())
            }
            storyRef.set(payload).await()
            Result.success(storyRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, storyRef.path)
            Result.failure(e)
        }
    }

    suspend fun markStoryViewed(storyId: String): Result<Unit> =
        runRepoWrite(OperationType.WRITE, "stories/$storyId/views/${auth.currentUser?.uid}") {
            val uid = requireUserId()
            val storyRef = db.collection("stories").document(storyId)
            val viewRef = storyRef.collection("views").document(uid)
            if (viewRef.get().await().exists()) return@runRepoWrite
            val batch = db.batch()
            batch.set(
                viewRef,
                mapOf(
                    "viewerId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(storyRef, mapOf("viewCount" to FieldValue.increment(1L)))
            batch.commit().await()
        }

    suspend fun deleteStory(storyId: String): Result<Unit> =
        runRepoWrite(OperationType.DELETE, "stories/$storyId") {
            requireUserId()
            db.collection("stories").document(storyId).delete().await()
        }

    // --- Direct Messages & Story Replies ---

    suspend fun sendMessage(
        sender: Profile,
        recipient: Profile,
        text: String,
        messageType: String = "text",
        mediaData: String = "",
        storyId: String = "",
        storyPreview: String = "",
        storyAuthorUsername: String = "",
    ): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Please sign in first."))
        if (recipient.userId.isBlank() || recipient.userId == uid) {
            return Result.failure(IllegalArgumentException("Invalid recipient"))
        }
        val cid = conversationDocId(uid, recipient.userId)
        val participants = sortedPair(uid, recipient.userId)
        return try {
            val cleanText = text.trim().take(1000)
            require(cleanText.isNotBlank() || mediaData.isNotBlank()) { "Message cannot be empty" }
            require(messageType in listOf("text", "story_reply", "photo")) { "Invalid message type" }
            require(mediaData.length <= 380_000) { "Photo attachment too large" }

            val convRef = db.collection("conversations").document(cid)
            val msgRef = convRef.collection("messages").document()
            val convSnap = convRef.get().await()

            val userA = if (participants[0] == uid) sender else recipient
            val userB = if (participants[1] == uid) sender else recipient
            val previewText = when {
                cleanText.isNotBlank() -> cleanText.take(500)
                messageType == "photo" -> "Sent a photo"
                else -> "Replied to story"
            }

            val batch = db.batch()
            if (!convSnap.exists()) {
                val convPayload = buildMap<String, Any> {
                    put("participantIds", participants)
                    put("userAId", userA.userId)
                    put("userAName", userA.displayName.ifBlank { "Creator" }.take(60))
                    put("userAUsername", userA.username.ifBlank { "creator" }.take(30))
                    if (userA.avatarData.isNotBlank()) put("userAAvatarData", userA.avatarData)
                    if (userA.avatarUrl.isNotBlank()) put("userAAvatarUrl", userA.avatarUrl)
                    put("userBId", userB.userId)
                    put("userBName", userB.displayName.ifBlank { "Creator" }.take(60))
                    put("userBUsername", userB.username.ifBlank { "creator" }.take(30))
                    if (userB.avatarData.isNotBlank()) put("userBAvatarData", userB.avatarData)
                    if (userB.avatarUrl.isNotBlank()) put("userBAvatarUrl", userB.avatarUrl)
                    put("lastMessageText", previewText)
                    put("lastMessageSenderId", uid)
                    put("lastMessageType", messageType)
                    put("lastMessageAt", FieldValue.serverTimestamp())
                    put("unreadBy", listOf(recipient.userId))
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(convRef, convPayload)
            } else {
                val convUpdates = buildMap<String, Any> {
                    put("lastMessageText", previewText)
                    put("lastMessageSenderId", uid)
                    put("lastMessageType", messageType)
                    put("lastMessageAt", FieldValue.serverTimestamp())
                    put("unreadBy", listOf(recipient.userId))
                    put("updatedAt", FieldValue.serverTimestamp())
                    put("userAName", userA.displayName.ifBlank { "Creator" }.take(60))
                    put("userAUsername", userA.username.ifBlank { "creator" }.take(30))
                    if (userA.avatarData.isNotBlank()) put("userAAvatarData", userA.avatarData)
                    if (userA.avatarUrl.isNotBlank()) put("userAAvatarUrl", userA.avatarUrl)
                    put("userBName", userB.displayName.ifBlank { "Creator" }.take(60))
                    put("userBUsername", userB.username.ifBlank { "creator" }.take(30))
                    if (userB.avatarData.isNotBlank()) put("userBAvatarData", userB.avatarData)
                    if (userB.avatarUrl.isNotBlank()) put("userBAvatarUrl", userB.avatarUrl)
                }
                batch.update(convRef, convUpdates)
            }

            val msgPayload = buildMap<String, Any> {
                put("conversationId", cid)
                put("participantIds", participants)
                put("senderId", uid)
                put("text", cleanText)
                put("messageType", messageType)
                if (mediaData.isNotBlank()) put("mediaData", mediaData)
                if (storyId.isNotBlank()) put("storyId", storyId.take(128))
                if (storyPreview.isNotBlank()) put("storyPreview", storyPreview.take(160))
                if (storyAuthorUsername.isNotBlank()) put("storyAuthorUsername", storyAuthorUsername.take(40))
                put("createdAt", FieldValue.serverTimestamp())
            }
            batch.set(msgRef, msgPayload)
            batch.commit().await()
            Result.success(cid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "conversations/$cid/messages")
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(conversationId: String): Result<Unit> =
        runRepoWrite(OperationType.UPDATE, "conversations/$conversationId") {
            val uid = requireUserId()
            val ref = db.collection("conversations").document(conversationId)
            val snap = ref.get().await()
            if (!snap.exists()) return@runRepoWrite
            @Suppress("UNCHECKED_CAST")
            val unread = (snap.get("unreadBy") as? List<String>).orEmpty()
            if (uid !in unread) return@runRepoWrite
            ref.update(
                mapOf(
                    "unreadBy" to unread.filter { it != uid },
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }

    private suspend inline fun runRepoWrite(
        operationType: OperationType,
        path: String,
        crossinline block: suspend () -> Unit,
    ): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, operationType, path)
        Result.failure(e)
    }

    private fun <T> Flow<T>.catchFirestore(path: String, op: OperationType): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser != null) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }
}
