package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.EncodedMedia
import com.example.data.MediaCodecUtil
import com.example.ui.PrismViewModel
import com.example.ui.components.PrismGradientButton
import com.example.ui.components.PrismMediaImage
import com.example.ui.components.VideoBadgeOverlay
import com.example.ui.theme.PrismCoral
import com.example.ui.theme.StoryPaletteGradients
import kotlinx.coroutines.launch

@Composable
fun CreateScreen(
    viewModel: PrismViewModel,
    initialStoryMode: Boolean = false,
    onPublished: (wasStory: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var isStoryMode by remember(initialStoryMode) { mutableStateOf(initialStoryMode) }
    var isTextStory by remember { mutableStateOf(false) }
    var selectedPalette by remember { mutableIntStateOf(0) }
    var pickedMedia by remember { mutableStateOf<EncodedMedia?>(null) }
    var isProcessingMedia by remember { mutableStateOf(false) }
    var caption by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf("") }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            isTextStory = false
            isProcessingMedia = true
            scope.launch {
                val encoded = MediaCodecUtil.encodeMediaUri(context, uri)
                if (encoded != null) {
                    pickedMedia = encoded
                } else {
                    viewModel.showToast("Could not process selected media")
                }
                isProcessingMedia = false
            }
        }
    }

    val canPublish = !isBusy && !isProcessingMedia && when {
        isStoryMode && isTextStory -> caption.isNotBlank()
        else -> pickedMedia != null || videoUrl.trim().startsWith("https://")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
            Text(
                text = stringResource(R.string.create_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(12.dp))

            // Mode Switcher (Post vs Story)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = !isStoryMode,
                    onClick = { isStoryMode = false; isTextStory = false },
                    label = {
                        Text(
                            stringResource(R.string.create_mode_post),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrismCoral,
                        selectedLabelColor = Color.White,
                    ),
                    modifier = Modifier.height(48.dp).testTag("create_mode_post_chip"),
                )
                FilterChip(
                    selected = isStoryMode,
                    onClick = { isStoryMode = true },
                    label = {
                        Text(
                            stringResource(R.string.create_mode_story),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrismCoral,
                        selectedLabelColor = Color.White,
                    ),
                    modifier = Modifier.height(48.dp).testTag("create_mode_story_chip"),
                )
                if (isStoryMode) {
                    FilterChip(
                        selected = isTextStory,
                        onClick = { isTextStory = !isTextStory },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.TextFields,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text(stringResource(R.string.create_text_story)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White,
                        ),
                        modifier = Modifier.height(48.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Preview Canvas
            if (isStoryMode && isTextStory) {
                val colors = StoryPaletteGradients[selectedPalette]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 5f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(colors))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = caption.ifBlank { stringResource(R.string.create_story_text_hint) },
                        style = MaterialTheme.typography.displayMedium.copy(color = Color.White),
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StoryPaletteGradients.forEachIndexed { idx, palette ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(palette))
                                .border(
                                    width = if (idx == selectedPalette) 3.dp else 1.dp,
                                    color = if (idx == selectedPalette) MaterialTheme.colorScheme.onBackground
                                    else Color.White.copy(alpha = 0.4f),
                                    shape = CircleShape,
                                )
                                .clickable { selectedPalette = idx },
                        )
                    }
                }
            } else {
                val media = pickedMedia
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (isStoryMode) 4f / 5f else 1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                        .testTag("create_pick_media_box"),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        isProcessingMedia -> {
                            CircularProgressIndicator(color = PrismCoral)
                        }
                        media != null -> {
                            PrismMediaImage(
                                mediaData = media.base64DataUri,
                                mediaUrl = "",
                                contentDescription = "Selected media preview",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                            if (media.isVideo) {
                                VideoBadgeOverlay(
                                    durationMs = media.durationMs,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(14.dp),
                                )
                            }
                        }
                        else -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(64.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.AddPhotoAlternate,
                                            contentDescription = null,
                                            tint = PrismCoral,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.create_pick_media),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.create_media_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        mediaPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Movie,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (pickedMedia != null) R.string.create_change_media
                            else R.string.create_pick_media
                        )
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = caption,
                onValueChange = {
                    val limit = if (isStoryMode) 280 else 2200
                    if (it.length <= limit) caption = it
                },
                placeholder = {
                    Text(
                        stringResource(
                            if (isStoryMode) R.string.create_story_text_hint
                            else R.string.create_caption_hint
                        )
                    )
                },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrismCoral),
                modifier = Modifier.fillMaxWidth().testTag("create_caption_input"),
            )

            if (!isStoryMode) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = location,
                    onValueChange = { if (it.length <= 100) location = it },
                    placeholder = { Text(stringResource(R.string.create_location_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.LocationOn, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrismCoral),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!(isStoryMode && isTextStory)) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = videoUrl,
                    onValueChange = { if (it.length <= 1000) videoUrl = it },
                    placeholder = { Text(stringResource(R.string.create_video_url_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrismCoral),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(18.dp))

            if (isBusy) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = PrismCoral)
                }
            } else {
                PrismGradientButton(
                    text = stringResource(
                        if (isStoryMode) R.string.create_share_story
                        else R.string.create_share_post
                    ),
                    enabled = canPublish,
                    onClick = {
                        val media = pickedMedia
                        val url = videoUrl.trim()
                        if (isStoryMode) {
                            val type = when {
                                isTextStory -> "text"
                                media?.isVideo == true || url.endsWith(".mp4", ignoreCase = true) -> "video"
                                else -> "photo"
                            }
                            viewModel.createStory(
                                mediaType = type,
                                mediaData = if (isTextStory) "" else media?.base64DataUri.orEmpty(),
                                mediaUrl = if (isTextStory) "" else url,
                                videoLocalUri = if (isTextStory) "" else media?.localVideoUri.orEmpty(),
                                caption = caption,
                                bgPalette = selectedPalette.toLong(),
                                durationMs = media?.durationMs ?: 0L,
                                onSuccess = {
                                    caption = ""
                                    location = ""
                                    videoUrl = ""
                                    pickedMedia = null
                                    onPublished(true)
                                },
                            )
                        } else {
                            val type = if (media?.isVideo == true || url.endsWith(".mp4", ignoreCase = true)) {
                                "video"
                            } else "photo"
                            viewModel.createPost(
                                mediaType = type,
                                mediaData = media?.base64DataUri.orEmpty(),
                                mediaUrl = url,
                                videoLocalUri = media?.localVideoUri.orEmpty(),
                                aspectRatio = media?.aspectRatio ?: 1.0,
                                caption = caption,
                                location = location,
                                durationMs = media?.durationMs ?: 0L,
                                onSuccess = {
                                    caption = ""
                                    location = ""
                                    videoUrl = ""
                                    pickedMedia = null
                                    onPublished(false)
                                },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("create_publish_button"),
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
