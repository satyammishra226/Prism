package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class EncodedMedia(
    val base64DataUri: String,
    val aspectRatio: Double,
    val isVideo: Boolean,
    val durationMs: Long = 0L,
    val localVideoUri: String = "",
)

object MediaCodecUtil {
    private const val MAX_PHOTO_BYTES = 280_000
    private const val MAX_AVATAR_BYTES = 110_000

    suspend fun encodeImageUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 780,
        maxBytes: Int = MAX_PHOTO_BYTES,
    ): EncodedMedia? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while (max(boundsOpts.outWidth, boundsOpts.outHeight) / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null

            val scaled = scaleDownBitmap(decoded, maxDimension)
            val aspect = (scaled.width.toDouble() / scaled.height.toDouble()).coerceIn(0.6, 1.9)
            val encoded = compressToDataUri(scaled, maxBytes)
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()

            EncodedMedia(
                base64DataUri = encoded,
                aspectRatio = aspect,
                isVideo = false,
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun encodeAvatarUri(context: Context, uri: Uri): String? =
        encodeImageUri(
            context = context,
            uri = uri,
            maxDimension = 300,
            maxBytes = MAX_AVATAR_BYTES,
        )?.base64DataUri

    suspend fun encodeVideoPoster(
        context: Context,
        uri: Uri,
        maxDimension: Int = 720,
    ): EncodedMedia? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext null
            val scaled = scaleDownBitmap(frame, maxDimension)
            val aspect = (scaled.width.toDouble() / scaled.height.toDouble()).coerceIn(0.6, 1.9)
            val encoded = compressToDataUri(scaled, MAX_PHOTO_BYTES)
            if (scaled !== frame) frame.recycle()
            scaled.recycle()

            EncodedMedia(
                base64DataUri = encoded,
                aspectRatio = aspect,
                isVideo = true,
                durationMs = durationMs,
                localVideoUri = uri.toString(),
            )
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // ignore
            }
        }
    }

    suspend fun encodeMediaUri(context: Context, uri: Uri): EncodedMedia? {
        val mime = try {
            context.contentResolver.getType(uri).orEmpty()
        } catch (_: Exception) {
            ""
        }
        return if (mime.startsWith("video/")) {
            encodeVideoPoster(context, uri)
        } else {
            encodeImageUri(context, uri)
        }
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = max(w, h)
        if (longest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longest.toFloat()
        val newW = (w * ratio).roundToInt().coerceAtLeast(1)
        val newH = (h * ratio).roundToInt().coerceAtLeast(1)
        val matrix = Matrix().apply { postScale(newW.toFloat() / w, newH.toFloat() / h) }
        return Bitmap.createBitmap(bitmap, 0, 0, w, h, matrix, true)
    }

    private fun compressToDataUri(bitmap: Bitmap, maxBytes: Int): String {
        val stream = ByteArrayOutputStream()
        var quality = 78
        do {
            stream.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            quality -= 10
        } while (stream.size() > maxBytes && quality >= 28)

        val b64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
    }

    fun decodeDataUri(data: String): Bitmap? {
        if (data.isBlank()) return null
        return try {
            val raw = if (data.startsWith("data:")) {
                data.substringAfter("base64,", "")
            } else {
                data
            }
            if (raw.isBlank()) return null
            val bytes = Base64.decode(raw, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}

fun followDocId(followerId: String, followingId: String): String = "${followerId}_${followingId}"

fun sortedPair(uid1: String, uid2: String): List<String> = listOf(uid1, uid2).sorted()

fun conversationDocId(uid1: String, uid2: String): String = sortedPair(uid1, uid2).joinToString("_")

fun formatRelativeTime(timestamp: Timestamp?): String {
    if (timestamp == null) return "now"
    val diffSec = ((System.currentTimeMillis() - timestamp.toDate().time) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "now"
        diffSec < 3600L -> "${diffSec / 60L}m"
        diffSec < 86_400L -> "${diffSec / 3600L}h"
        diffSec < 604_800L -> "${diffSec / 86_400L}d"
        else -> "${diffSec / 604_800L}w"
    }
}

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 10_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.coerceAtLeast(0L).toString()
}
