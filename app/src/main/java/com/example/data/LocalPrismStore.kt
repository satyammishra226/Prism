package com.example.data

import android.content.Context
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.Locale
import java.util.UUID

data class LocalSnapshot(
    val activeUserId: String,
    val profiles: List<Profile>,
    val posts: List<Post>,
    val stories: List<Story>,
    val follows: List<Follow>,
    val postLikes: Map<String, Set<String>>,
    val comments: Map<String, List<Comment>>,
    val storyViews: Map<String, Set<String>>,
    val savedByUser: Map<String, Set<String>>,
    val conversations: List<Conversation>,
    val messages: Map<String, List<Message>>,
)

class LocalPrismStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "prism_local_state.json")

    private val _state = MutableStateFlow(loadInitial())
    val state: StateFlow<LocalSnapshot> = _state.asStateFlow()

    val activeUserId: String get() = _state.value.activeUserId

    private fun loadInitial(): LocalSnapshot {
        if (file.exists()) {
            try {
                val parsed = decodeSnapshot(JSONObject(file.readText()))
                if (parsed.profiles.isNotEmpty()) return parsed
            } catch (_: Exception) {
                // Fall through to clean initial account
            }
        }
        val defaultId = "local_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val now = Timestamp.now()
        val defaultProfile = Profile(
            id = defaultId,
            userId = defaultId,
            username = "creator",
            displayName = "Creator",
            bio = "Tap Edit profile to personalize your Prism account.",
            createdAt = now,
            updatedAt = now,
        )
        return LocalSnapshot(
            activeUserId = defaultId,
            profiles = listOf(defaultProfile),
            posts = emptyList(),
            stories = emptyList(),
            follows = emptyList(),
            postLikes = emptyMap(),
            comments = emptyMap(),
            storyViews = emptyMap(),
            savedByUser = emptyMap(),
            conversations = emptyList(),
            messages = emptyMap(),
        )
    }

    private suspend fun updateAndPersist(transform: (LocalSnapshot) -> LocalSnapshot) {
        val next = transform(_state.value)
        _state.value = next
        withContext(Dispatchers.IO) {
            try {
                file.writeText(encodeSnapshot(next).toString())
            } catch (_: Exception) {
                // Ignore disk write failure in memory mode
            }
        }
    }

    suspend fun createLocalAccount(
        displayName: String,
        username: String,
        bio: String,
        avatarData: String = "",
    ): Result<Profile> = try {
        val cleanName = displayName.trim()
        val cleanUsername = username.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9._]"), "")
        val cleanBio = bio.trim().take(220)
        require(cleanName.length in 1..60) { "Display name must be 1–60 characters" }
        require(cleanUsername.length in 2..30) { "Username must be 2–30 letters or numbers" }
        val newId = "local_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val now = Timestamp.now()
        val profile = Profile(
            id = newId,
            userId = newId,
            username = cleanUsername,
            displayName = cleanName,
            bio = cleanBio,
            avatarData = avatarData,
            createdAt = now,
            updatedAt = now,
        )
        updateAndPersist { cur ->
            cur.copy(
                activeUserId = newId,
                profiles = cur.profiles + profile,
            )
        }
        Result.success(profile)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun switchLocalAccount(userId: String) {
        updateAndPersist { cur ->
            if (cur.profiles.any { it.userId == userId }) cur.copy(activeUserId = userId) else cur
        }
    }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarData: String?,
    ): Result<Unit> = try {
        val cleanName = displayName.trim()
        val cleanUsername = username.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9._]"), "")
        val cleanBio = bio.trim()
        require(cleanName.length in 1..60) { "Display name must be 1–60 characters" }
        require(cleanUsername.length in 2..30) { "Username must be 2–30 letters or numbers" }
        require(cleanBio.length <= 220) { "Bio must be under 220 characters" }
        val now = Timestamp.now()
        updateAndPersist { cur ->
            val uid = cur.activeUserId
            cur.copy(
                profiles = cur.profiles.map { p ->
                    if (p.userId == uid) {
                        p.copy(
                            displayName = cleanName,
                            username = cleanUsername,
                            bio = cleanBio,
                            avatarData = avatarData ?: p.avatarData,
                            updatedAt = now,
                        )
                    } else p
                }
            )
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleFollow(targetUserId: String): Result<Unit> = try {
        updateAndPersist { cur ->
            val uid = cur.activeUserId
            if (targetUserId.isBlank() || targetUserId == uid) return@updateAndPersist cur
            val fid = followDocId(uid, targetUserId)
            val exists = cur.follows.any { it.id == fid }
            val nextFollows = if (exists) {
                cur.follows.filterNot { it.id == fid }
            } else {
                cur.follows + Follow(
                    id = fid,
                    followerId = uid,
                    followingId = targetUserId,
                    createdAt = Timestamp.now(),
                )
            }
            val delta = if (exists) -1L else 1L
            val nextProfiles = cur.profiles.map { p ->
                when (p.userId) {
                    targetUserId -> p.copy(followersCount = (p.followersCount + delta).coerceAtLeast(0L))
                    uid -> p.copy(followingCount = (p.followingCount + delta).coerceAtLeast(0L))
                    else -> p
                }
            }
            cur.copy(follows = nextFollows, profiles = nextProfiles)
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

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
    ): Result<String> = try {
        require(mediaData.isNotBlank() || mediaUrl.isNotBlank()) { "Please choose a photo or video" }
        val postId = "post_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = Timestamp.now()
        val post = Post(
            id = postId,
            authorId = author.userId,
            authorUsername = author.username.ifBlank { "creator" }.take(30),
            authorDisplayName = author.displayName.ifBlank { "Creator" }.take(60),
            authorAvatarData = author.avatarData,
            authorAvatarUrl = author.avatarUrl,
            mediaType = mediaType,
            mediaData = mediaData,
            mediaUrl = mediaUrl.trim().take(1000),
            videoLocalUri = videoLocalUri.take(1000),
            aspectRatio = aspectRatio.coerceIn(0.5, 2.5),
            caption = caption.trim().take(2200),
            location = location.trim().take(100),
            durationMs = durationMs.coerceAtLeast(0L),
            createdAt = now,
            updatedAt = now,
        )
        updateAndPersist { cur ->
            cur.copy(
                posts = listOf(post) + cur.posts,
                profiles = cur.profiles.map { p ->
                    if (p.userId == author.userId) p.copy(postsCount = p.postsCount + 1L) else p
                },
            )
        }
        Result.success(postId)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deletePost(postId: String): Result<Unit> = try {
        updateAndPersist { cur ->
            val target = cur.posts.firstOrNull { it.id == postId } ?: return@updateAndPersist cur
            cur.copy(
                posts = cur.posts.filterNot { it.id == postId },
                profiles = cur.profiles.map { p ->
                    if (p.userId == target.authorId) {
                        p.copy(postsCount = (p.postsCount - 1L).coerceAtLeast(0L))
                    } else p
                },
                postLikes = cur.postLikes - postId,
                comments = cur.comments - postId,
            )
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleLike(postId: String): Result<Unit> = try {
        updateAndPersist { cur ->
            val uid = cur.activeUserId
            val currentLikes = cur.postLikes[postId].orEmpty()
            val liked = uid in currentLikes
            val updatedLikes = if (liked) currentLikes - uid else currentLikes + uid
            val delta = if (liked) -1L else 1L
            cur.copy(
                postLikes = cur.postLikes + (postId to updatedLikes),
                posts = cur.posts.map { p ->
                    if (p.id == postId) p.copy(likesCount = (p.likesCount + delta).coerceAtLeast(0L)) else p
                },
            )
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addComment(postId: String, author: Profile, text: String): Result<Unit> = try {
        val cleanText = text.trim()
        require(cleanText.length in 1..500) { "Comment must be 1–500 characters" }
        val comment = Comment(
            id = "cmt_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            postId = postId,
            authorId = author.userId,
            authorUsername = author.username.ifBlank { "creator" }.take(30),
            authorAvatarData = author.avatarData,
            authorAvatarUrl = author.avatarUrl,
            text = cleanText,
            createdAt = Timestamp.now(),
        )
        updateAndPersist { cur ->
            val nextComments = cur.comments[postId].orEmpty() + comment
            cur.copy(
                comments = cur.comments + (postId to nextComments),
                posts = cur.posts.map { p ->
                    if (p.id == postId) p.copy(commentsCount = p.commentsCount + 1L) else p
                },
            )
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteComment(postId: String, commentId: String): Result<Unit> = try {
        updateAndPersist { cur ->
            val existing = cur.comments[postId].orEmpty()
            val filtered = existing.filterNot { it.id == commentId }
            val delta = (filtered.size - existing.size).toLong()
            cur.copy(
                comments = cur.comments + (postId to filtered),
                posts = cur.posts.map { p ->
                    if (p.id == postId) p.copy(commentsCount = (p.commentsCount + delta).coerceAtLeast(0L)) else p
                },
            )
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleSavePost(postId: String): Result<Boolean> = try {
        var nowSaved = false
        updateAndPersist { cur ->
            val uid = cur.activeUserId
            val current = cur.savedByUser[uid].orEmpty()
            nowSaved = postId !in current
            val next = if (nowSaved) current + postId else current - postId
            cur.copy(savedByUser = cur.savedByUser + (uid to next))
        }
        Result.success(nowSaved)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun createStory(
        author: Profile,
        mediaType: String,
        mediaData: String,
        mediaUrl: String,
        videoLocalUri: String,
        caption: String,
        bgPalette: Long,
        durationMs: Long,
    ): Result<String> = try {
        val cleanCaption = caption.trim().take(280)
        if (mediaType == "text") {
            require(cleanCaption.isNotBlank()) { "Please write something for your story" }
        } else {
            require(mediaData.isNotBlank() || mediaUrl.isNotBlank()) { "Please choose media" }
        }
        val storyId = "st_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val story = Story(
            id = storyId,
            authorId = author.userId,
            authorUsername = author.username.ifBlank { "creator" }.take(30),
            authorDisplayName = author.displayName.ifBlank { "Creator" }.take(60),
            authorAvatarData = author.avatarData,
            authorAvatarUrl = author.avatarUrl,
            mediaType = mediaType,
            mediaData = mediaData,
            mediaUrl = mediaUrl.trim().take(1000),
            videoLocalUri = videoLocalUri.take(1000),
            caption = cleanCaption,
            bgPalette = bgPalette.coerceIn(0L, 5L),
            durationMs = durationMs.coerceAtLeast(0L),
            viewCount = 0L,
            expiresAtMs = System.currentTimeMillis() + 86_400_000L,
            createdAt = Timestamp.now(),
        )
        updateAndPersist { cur ->
            cur.copy(stories = cur.stories + story)
        }
        Result.success(storyId)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun markStoryViewed(storyId: String) {
        updateAndPersist { cur ->
            val uid = cur.activeUserId
            val viewers = cur.storyViews[storyId].orEmpty()
            if (uid in viewers) return@updateAndPersist cur
            cur.copy(
                storyViews = cur.storyViews + (storyId to (viewers + uid)),
                stories = cur.stories.map { s ->
                    if (s.id == storyId) s.copy(viewCount = s.viewCount + 1L) else s
                },
            )
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> = try {
        updateAndPersist { cur ->
            cur.copy(
                stories = cur.stories.filterNot { it.id == storyId },
                storyViews = cur.storyViews - storyId,
            )
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun sendMessage(
        sender: Profile,
        recipient: Profile,
        text: String,
        messageType: String,
        mediaData: String,
        storyId: String,
        storyPreview: String,
        storyAuthorUsername: String,
    ): Result<String> = try {
        val cleanText = text.trim().take(1000)
        require(cleanText.isNotBlank() || mediaData.isNotBlank()) { "Message cannot be empty" }
        val cid = conversationDocId(sender.userId, recipient.userId)
        val participants = sortedPair(sender.userId, recipient.userId)
        val now = Timestamp.now()
        val userA = if (participants[0] == sender.userId) sender else recipient
        val userB = if (participants[1] == sender.userId) sender else recipient
        val preview = when {
            cleanText.isNotBlank() -> cleanText.take(500)
            messageType == "photo" -> "Sent a photo"
            else -> "Replied to story"
        }
        val msg = Message(
            id = "msg_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            conversationId = cid,
            participantIds = participants,
            senderId = sender.userId,
            text = cleanText,
            messageType = messageType,
            mediaData = mediaData,
            storyId = storyId,
            storyPreview = storyPreview,
            storyAuthorUsername = storyAuthorUsername,
            createdAt = now,
        )
        updateAndPersist { cur ->
            val existingConv = cur.conversations.firstOrNull { it.id == cid }
            val nextConv = Conversation(
                id = cid,
                participantIds = participants,
                userAId = userA.userId,
                userAName = userA.displayName,
                userAUsername = userA.username,
                userAAvatarData = userA.avatarData,
                userAAvatarUrl = userA.avatarUrl,
                userBId = userB.userId,
                userBName = userB.displayName,
                userBUsername = userB.username,
                userBAvatarData = userB.avatarData,
                userBAvatarUrl = userB.avatarUrl,
                lastMessageText = preview,
                lastMessageSenderId = sender.userId,
                lastMessageType = messageType,
                lastMessageAt = now,
                unreadBy = listOf(recipient.userId),
                createdAt = existingConv?.createdAt ?: now,
                updatedAt = now,
            )
            val otherConvs = cur.conversations.filterNot { it.id == cid }
            val nextMsgs = cur.messages[cid].orEmpty() + msg
            cur.copy(
                conversations = listOf(nextConv) + otherConvs,
                messages = cur.messages + (cid to nextMsgs),
            )
        }
        Result.success(cid)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun markConversationRead(conversationId: String) {
        updateAndPersist { cur ->
            val uid = cur.activeUserId
            cur.copy(
                conversations = cur.conversations.map { conv ->
                    if (conv.id == conversationId && uid in conv.unreadBy) {
                        conv.copy(unreadBy = conv.unreadBy.filterNot { it == uid })
                    } else conv
                }
            )
        }
    }

    // --- JSON Serialization ---

    private fun encodeSnapshot(s: LocalSnapshot): JSONObject = JSONObject().apply {
        put("activeUserId", s.activeUserId)
        put("profiles", JSONArray().apply {
            s.profiles.forEach { p ->
                put(JSONObject().apply {
                    put("userId", p.userId)
                    put("username", p.username)
                    put("displayName", p.displayName)
                    put("bio", p.bio)
                    put("avatarData", p.avatarData)
                    put("avatarUrl", p.avatarUrl)
                    put("followersCount", p.followersCount)
                    put("followingCount", p.followingCount)
                    put("postsCount", p.postsCount)
                    put("createdAtMs", p.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", p.updatedAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("posts", JSONArray().apply {
            s.posts.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("authorId", p.authorId)
                    put("authorUsername", p.authorUsername)
                    put("authorDisplayName", p.authorDisplayName)
                    put("authorAvatarData", p.authorAvatarData)
                    put("authorAvatarUrl", p.authorAvatarUrl)
                    put("mediaType", p.mediaType)
                    put("mediaData", p.mediaData)
                    put("mediaUrl", p.mediaUrl)
                    put("videoLocalUri", p.videoLocalUri)
                    put("aspectRatio", p.aspectRatio)
                    put("caption", p.caption)
                    put("location", p.location)
                    put("durationMs", p.durationMs)
                    put("likesCount", p.likesCount)
                    put("commentsCount", p.commentsCount)
                    put("createdAtMs", p.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", p.updatedAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("stories", JSONArray().apply {
            s.stories.forEach { st ->
                put(JSONObject().apply {
                    put("id", st.id)
                    put("authorId", st.authorId)
                    put("authorUsername", st.authorUsername)
                    put("authorDisplayName", st.authorDisplayName)
                    put("authorAvatarData", st.authorAvatarData)
                    put("authorAvatarUrl", st.authorAvatarUrl)
                    put("mediaType", st.mediaType)
                    put("mediaData", st.mediaData)
                    put("mediaUrl", st.mediaUrl)
                    put("videoLocalUri", st.videoLocalUri)
                    put("caption", st.caption)
                    put("bgPalette", st.bgPalette)
                    put("durationMs", st.durationMs)
                    put("viewCount", st.viewCount)
                    put("expiresAtMs", st.expiresAtMs)
                    put("createdAtMs", st.createdAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("follows", JSONArray().apply {
            s.follows.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id)
                    put("followerId", f.followerId)
                    put("followingId", f.followingId)
                    put("createdAtMs", f.createdAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("postLikes", encodeStringSetMap(s.postLikes))
        put("storyViews", encodeStringSetMap(s.storyViews))
        put("savedByUser", encodeStringSetMap(s.savedByUser))
        put("comments", JSONObject().apply {
            s.comments.forEach { (postId, list) ->
                put(postId, JSONArray().apply {
                    list.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("postId", c.postId)
                            put("authorId", c.authorId)
                            put("authorUsername", c.authorUsername)
                            put("authorAvatarData", c.authorAvatarData)
                            put("authorAvatarUrl", c.authorAvatarUrl)
                            put("text", c.text)
                            put("createdAtMs", c.createdAt?.toDate()?.time ?: 0L)
                        })
                    }
                })
            }
        })
        put("conversations", JSONArray().apply {
            s.conversations.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("participantIds", JSONArray(c.participantIds))
                    put("userAId", c.userAId)
                    put("userAName", c.userAName)
                    put("userAUsername", c.userAUsername)
                    put("userAAvatarData", c.userAAvatarData)
                    put("userAAvatarUrl", c.userAAvatarUrl)
                    put("userBId", c.userBId)
                    put("userBName", c.userBName)
                    put("userBUsername", c.userBUsername)
                    put("userBAvatarData", c.userBAvatarData)
                    put("userBAvatarUrl", c.userBAvatarUrl)
                    put("lastMessageText", c.lastMessageText)
                    put("lastMessageSenderId", c.lastMessageSenderId)
                    put("lastMessageType", c.lastMessageType)
                    put("lastMessageAtMs", c.lastMessageAt?.toDate()?.time ?: 0L)
                    put("unreadBy", JSONArray(c.unreadBy))
                    put("createdAtMs", c.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", c.updatedAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("messages", JSONObject().apply {
            s.messages.forEach { (cid, list) ->
                put(cid, JSONArray().apply {
                    list.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("conversationId", m.conversationId)
                            put("participantIds", JSONArray(m.participantIds))
                            put("senderId", m.senderId)
                            put("text", m.text)
                            put("messageType", m.messageType)
                            put("mediaData", m.mediaData)
                            put("storyId", m.storyId)
                            put("storyPreview", m.storyPreview)
                            put("storyAuthorUsername", m.storyAuthorUsername)
                            put("createdAtMs", m.createdAt?.toDate()?.time ?: 0L)
                        })
                    }
                })
            }
        })
    }

    private fun decodeSnapshot(o: JSONObject): LocalSnapshot {
        val nowMs = System.currentTimeMillis()
        val profiles = o.optJSONArray("profiles")?.let { arr ->
            List(arr.length()) { i ->
                val j = arr.getJSONObject(i)
                Profile(
                    id = j.optString("userId"),
                    userId = j.optString("userId"),
                    username = j.optString("username"),
                    displayName = j.optString("displayName"),
                    bio = j.optString("bio"),
                    avatarData = j.optString("avatarData"),
                    avatarUrl = j.optString("avatarUrl"),
                    followersCount = j.optLong("followersCount"),
                    followingCount = j.optLong("followingCount"),
                    postsCount = j.optLong("postsCount"),
                    createdAt = ts(j.optLong("createdAtMs")),
                    updatedAt = ts(j.optLong("updatedAtMs")),
                )
            }
        }.orEmpty()

        val posts = o.optJSONArray("posts")?.let { arr ->
            List(arr.length()) { i ->
                val j = arr.getJSONObject(i)
                Post(
                    id = j.optString("id"),
                    authorId = j.optString("authorId"),
                    authorUsername = j.optString("authorUsername"),
                    authorDisplayName = j.optString("authorDisplayName"),
                    authorAvatarData = j.optString("authorAvatarData"),
                    authorAvatarUrl = j.optString("authorAvatarUrl"),
                    mediaType = j.optString("mediaType", "photo"),
                    mediaData = j.optString("mediaData"),
                    mediaUrl = j.optString("mediaUrl"),
                    videoLocalUri = j.optString("videoLocalUri"),
                    aspectRatio = j.optDouble("aspectRatio", 1.0),
                    caption = j.optString("caption"),
                    location = j.optString("location"),
                    durationMs = j.optLong("durationMs"),
                    likesCount = j.optLong("likesCount"),
                    commentsCount = j.optLong("commentsCount"),
                    createdAt = ts(j.optLong("createdAtMs")),
                    updatedAt = ts(j.optLong("updatedAtMs")),
                )
            }
        }.orEmpty()

        val stories = o.optJSONArray("stories")?.let { arr ->
            List(arr.length()) { i ->
                val j = arr.getJSONObject(i)
                Story(
                    id = j.optString("id"),
                    authorId = j.optString("authorId"),
                    authorUsername = j.optString("authorUsername"),
                    authorDisplayName = j.optString("authorDisplayName"),
                    authorAvatarData = j.optString("authorAvatarData"),
                    authorAvatarUrl = j.optString("authorAvatarUrl"),
                    mediaType = j.optString("mediaType", "photo"),
                    mediaData = j.optString("mediaData"),
                    mediaUrl = j.optString("mediaUrl"),
                    videoLocalUri = j.optString("videoLocalUri"),
                    caption = j.optString("caption"),
                    bgPalette = j.optLong("bgPalette"),
                    durationMs = j.optLong("durationMs"),
                    viewCount = j.optLong("viewCount"),
                    expiresAtMs = j.optLong("expiresAtMs"),
                    createdAt = ts(j.optLong("createdAtMs")),
                )
            }.filter { it.expiresAtMs > nowMs }
        }.orEmpty()

        val follows = o.optJSONArray("follows")?.let { arr ->
            List(arr.length()) { i ->
                val j = arr.getJSONObject(i)
                Follow(
                    id = j.optString("id"),
                    followerId = j.optString("followerId"),
                    followingId = j.optString("followingId"),
                    createdAt = ts(j.optLong("createdAtMs")),
                )
            }
        }.orEmpty()

        val comments = mutableMapOf<String, List<Comment>>()
        o.optJSONObject("comments")?.let { obj ->
            obj.keys().forEach { postId ->
                val arr = obj.optJSONArray(postId) ?: return@forEach
                comments[postId] = List(arr.length()) { i ->
                    val j = arr.getJSONObject(i)
                    Comment(
                        id = j.optString("id"),
                        postId = j.optString("postId"),
                        authorId = j.optString("authorId"),
                        authorUsername = j.optString("authorUsername"),
                        authorAvatarData = j.optString("authorAvatarData"),
                        authorAvatarUrl = j.optString("authorAvatarUrl"),
                        text = j.optString("text"),
                        createdAt = ts(j.optLong("createdAtMs")),
                    )
                }
            }
        }

        val conversations = o.optJSONArray("conversations")?.let { arr ->
            List(arr.length()) { i ->
                val j = arr.getJSONObject(i)
                Conversation(
                    id = j.optString("id"),
                    participantIds = j.optJSONArray("participantIds").toStringList(),
                    userAId = j.optString("userAId"),
                    userAName = j.optString("userAName"),
                    userAUsername = j.optString("userAUsername"),
                    userAAvatarData = j.optString("userAAvatarData"),
                    userAAvatarUrl = j.optString("userAAvatarUrl"),
                    userBId = j.optString("userBId"),
                    userBName = j.optString("userBName"),
                    userBUsername = j.optString("userBUsername"),
                    userBAvatarData = j.optString("userBAvatarData"),
                    userBAvatarUrl = j.optString("userBAvatarUrl"),
                    lastMessageText = j.optString("lastMessageText"),
                    lastMessageSenderId = j.optString("lastMessageSenderId"),
                    lastMessageType = j.optString("lastMessageType", "text"),
                    lastMessageAt = ts(j.optLong("lastMessageAtMs")),
                    unreadBy = j.optJSONArray("unreadBy").toStringList(),
                    createdAt = ts(j.optLong("createdAtMs")),
                    updatedAt = ts(j.optLong("updatedAtMs")),
                )
            }
        }.orEmpty()

        val messages = mutableMapOf<String, List<Message>>()
        o.optJSONObject("messages")?.let { obj ->
            obj.keys().forEach { cid ->
                val arr = obj.optJSONArray(cid) ?: return@forEach
                messages[cid] = List(arr.length()) { i ->
                    val j = arr.getJSONObject(i)
                    Message(
                        id = j.optString("id"),
                        conversationId = j.optString("conversationId"),
                        participantIds = j.optJSONArray("participantIds").toStringList(),
                        senderId = j.optString("senderId"),
                        text = j.optString("text"),
                        messageType = j.optString("messageType", "text"),
                        mediaData = j.optString("mediaData"),
                        storyId = j.optString("storyId"),
                        storyPreview = j.optString("storyPreview"),
                        storyAuthorUsername = j.optString("storyAuthorUsername"),
                        createdAt = ts(j.optLong("createdAtMs")),
                    )
                }
            }
        }

        val activeId = o.optString("activeUserId")
            .takeIf { id -> profiles.any { it.userId == id } }
            ?: profiles.firstOrNull()?.userId.orEmpty()

        return LocalSnapshot(
            activeUserId = activeId,
            profiles = profiles,
            posts = posts,
            stories = stories,
            follows = follows,
            postLikes = decodeStringSetMap(o.optJSONObject("postLikes")),
            comments = comments,
            storyViews = decodeStringSetMap(o.optJSONObject("storyViews")),
            savedByUser = decodeStringSetMap(o.optJSONObject("savedByUser")),
            conversations = conversations,
            messages = messages,
        )
    }

    private fun encodeStringSetMap(map: Map<String, Set<String>>): JSONObject = JSONObject().apply {
        map.forEach { (k, v) -> put(k, JSONArray(v.toList())) }
    }

    private fun decodeStringSetMap(obj: JSONObject?): Map<String, Set<String>> {
        if (obj == null) return emptyMap()
        val result = mutableMapOf<String, Set<String>>()
        obj.keys().forEach { k -> result[k] = obj.optJSONArray(k).toStringList().toSet() }
        return result
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { i -> optString(i) }
    }

    private fun ts(ms: Long): Timestamp? = if (ms > 0L) Timestamp(Date(ms)) else null
}
