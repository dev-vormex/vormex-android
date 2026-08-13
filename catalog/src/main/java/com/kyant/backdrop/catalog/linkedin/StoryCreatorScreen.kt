package com.kyant.backdrop.catalog.linkedin

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.kyant.backdrop.catalog.media.MediaReadSafety
import com.kyant.backdrop.catalog.network.models.StoryCategory
import com.kyant.backdrop.catalog.network.models.StoryVisibility
import com.kyant.backdrop.catalog.ui.BasicText
import com.kyant.backdrop.catalog.ui.BasicTextField

@Composable
fun StoryCreatorDialog(
    onDismiss: () -> Unit,
    onCreateStory: (
        mediaType: String,
        mediaBytes: Pair<ByteArray, String>?,
        textContent: String?,
        backgroundColor: String?,
        category: String,
        visibility: String,
        linkUrl: String?,
        linkTitle: String?
    ) -> Unit,
    isCreating: Boolean = false
) {
    Dialog(
        onDismissRequest = { if (!isCreating) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isCreating,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        StoryCreator(
            onDismiss = onDismiss,
            onCreateStory = onCreateStory,
            isCreating = isCreating
        )
    }
}

@Composable
private fun StoryCreator(
    onDismiss: () -> Unit,
    onCreateStory: (
        mediaType: String,
        mediaBytes: Pair<ByteArray, String>?,
        textContent: String?,
        backgroundColor: String?,
        category: String,
        visibility: String,
        linkUrl: String?,
        linkTitle: String?
    ) -> Unit,
    isCreating: Boolean
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }

    DisposableEffect(hostActivity) {
        hostActivity?.let { activity ->
            val window = activity.window
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            onDispose {
                controller.show(WindowInsetsCompat.Type.systemBars())
                WindowCompat.setDecorFitsSystemWindows(window, true)
            }
        } ?: onDispose { }
    }

    var storyType by remember { mutableStateOf("IMAGE") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var textContent by remember { mutableStateOf("") }
    var selectedBackgroundColor by remember { mutableStateOf("#1a1a2e") }
    var selectedCategory by remember { mutableStateOf("GENERAL") }
    var selectedVisibility by remember { mutableStateOf("PUBLIC") }
    var linkUrl by remember { mutableStateOf("") }
    var linkTitle by remember { mutableStateOf("") }
    var showLinkInput by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            selectedImageUri = it
            selectedVideoUri = null
            storyType = "IMAGE"
        }
    }
    val videoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            selectedVideoUri = it
            selectedImageUri = null
            storyType = "VIDEO"
        }
    }

    val backgroundColors = listOf(
        "#1a1a2e", "#16213e", "#0f3460", "#e94560",
        "#533483", "#2c061f", "#374045", "#ff6b6b",
        "#4ecdc4", "#45b7d1", "#96ceb4", "#ffeaa7"
    )
    val canShare = when (storyType) {
        "IMAGE" -> selectedImageUri != null
        "VIDEO" -> selectedVideoUri != null
        else -> textContent.isNotBlank()
    }

    fun shareStory() {
        if (!canShare || isCreating) return
        val mediaBytes = try {
            when (storyType) {
                "IMAGE" -> selectedImageUri?.let { uri ->
                    MediaReadSafety.readMediaBytes(
                        context = context,
                        uri = uri,
                        fallbackFileName = "story.jpg",
                        maxBytes = MediaReadSafety.MaxStoryMediaBytes,
                        label = "Story image"
                    ).first to context.resolveStoryMimeType(uri, "IMAGE")
                }
                "VIDEO" -> selectedVideoUri?.let { uri ->
                    MediaReadSafety.readMediaBytes(
                        context = context,
                        uri = uri,
                        fallbackFileName = "story.mp4",
                        maxBytes = MediaReadSafety.MaxStoryMediaBytes,
                        label = "Story video"
                    ).first to context.resolveStoryMimeType(uri, "VIDEO")
                }
                else -> null
            }
        } catch (error: Exception) {
            Toast.makeText(context, error.message ?: "Could not read this media", Toast.LENGTH_LONG).show()
            return
        }

        onCreateStory(
            storyType,
            mediaBytes,
            textContent.trim().takeIf { storyType == "TEXT" && it.isNotEmpty() },
            selectedBackgroundColor.takeIf { storyType == "TEXT" },
            selectedCategory,
            selectedVisibility,
            linkUrl.trim().takeIf { it.isNotEmpty() },
            linkTitle.trim().takeIf { it.isNotEmpty() }
        )
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The editor canvas uses the same full-screen crop as the viewer. What users see here
        // is therefore the framing that will be shown after publishing.
        when (storyType) {
            "IMAGE" -> StoryImageCanvas(
                uri = selectedImageUri,
                context = context,
                onPick = { imagePickerLauncher.launch("image/*") }
            )
            "VIDEO" -> StoryVideoCanvas(
                uri = selectedVideoUri,
                onPick = { videoPickerLauncher.launch("video/*") }
            )
            else -> StoryTextCanvas(
                text = textContent,
                onTextChanged = { textContent = it.take(1_000) },
                backgroundColor = selectedBackgroundColor
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                    )
                )
        )

        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleAction(label = "×", enabled = !isCreating, onClick = onDismiss)
                Spacer(Modifier.width(12.dp))
                BasicText(
                    "New story",
                    style = TextStyle(Color.White, 17.sp, FontWeight.SemiBold),
                    modifier = Modifier.weight(1f)
                )
                if ((storyType == "IMAGE" && selectedImageUri != null) ||
                    (storyType == "VIDEO" && selectedVideoUri != null)
                ) {
                    CircleAction(
                        label = "↻",
                        enabled = !isCreating,
                        onClick = {
                            if (storyType == "IMAGE") imagePickerLauncher.launch("image/*")
                            else videoPickerLauncher.launch("video/*")
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StoryModeChip("Photo", storyType == "IMAGE") {
                    storyType = "IMAGE"
                    if (selectedImageUri == null) imagePickerLauncher.launch("image/*")
                }
                StoryModeChip("Video", storyType == "VIDEO") {
                    storyType = "VIDEO"
                    if (selectedVideoUri == null) videoPickerLauncher.launch("video/*")
                }
                StoryModeChip("Text", storyType == "TEXT") { storyType = "TEXT" }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(300.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                )
        )

        Column(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            if (storyType == "TEXT") {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    backgroundColors.forEach { colorHex ->
                        val color = runCatching {
                            Color(android.graphics.Color.parseColor(colorHex))
                        }.getOrDefault(Color.Gray)
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    2.dp,
                                    if (selectedBackgroundColor == colorHex) Color.White else Color.Transparent,
                                    CircleShape
                                )
                                .clickable { selectedBackgroundColor = colorHex }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StoryCategory.ALL_CATEGORIES.forEach { category ->
                    SmallChoiceChip(
                        label = category.label,
                        selected = selectedCategory == category.id,
                        onClick = { selectedCategory = category.id }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StoryVisibility.ALL_OPTIONS.forEach { visibility ->
                        SmallChoiceChip(
                            label = visibility.label,
                            selected = selectedVisibility == visibility.id,
                            onClick = { selectedVisibility = visibility.id }
                        )
                    }
                }
                SmallChoiceChip(
                    label = if (showLinkInput) "Hide link" else "Add link",
                    selected = showLinkInput,
                    onClick = { showLinkInput = !showLinkInput }
                )
            }

            if (showLinkInput) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StoryInput(
                        value = linkUrl,
                        onValueChange = { linkUrl = it },
                        placeholder = "https://…",
                        modifier = Modifier.weight(1f)
                    )
                    StoryInput(
                        value = linkTitle,
                        onValueChange = { linkTitle = it },
                        placeholder = "Title",
                        modifier = Modifier.weight(0.65f)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (canShare && !isCreating) Color.White else Color.White.copy(alpha = 0.28f))
                    .clickable(enabled = canShare && !isCreating) { shareStory() },
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    if (isCreating) "Sharing…" else "Share to your story",
                    style = TextStyle(Color.Black, 15.sp, FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun StoryImageCanvas(uri: Uri?, context: Context, onPick: () -> Unit) {
    if (uri == null) {
        EmptyStoryCanvas("Choose a photo", "Your photo will fill the story preview", onPick)
        return
    }
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(uri)
            .crossfade(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build(),
        contentDescription = "Story photo preview",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().background(Color.Black)
    )
}

@Composable
private fun StoryVideoCanvas(uri: Uri?, onPick: () -> Unit) {
    if (uri == null) {
        EmptyStoryCanvas("Choose a video", "Videos play here before you share", onPick)
        return
    }
    StoryVideoPlayer(
        videoUrl = uri.toString(),
        isPaused = false,
        onDurationDetected = {},
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun StoryTextCanvas(
    text: String,
    onTextChanged: (String) -> Unit,
    backgroundColor: String
) {
    val color = runCatching {
        Color(android.graphics.Color.parseColor(backgroundColor))
    }.getOrDefault(Color(0xFF1A1A2E))
    Box(Modifier.fillMaxSize().background(color), contentAlignment = Alignment.Center) {
        BasicTextField(
            value = text,
            onValueChange = onTextChanged,
            textStyle = TextStyle(
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(Color.White),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.Center) {
                    if (text.isEmpty()) {
                        BasicText(
                            "Tap to type",
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.58f),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}

@Composable
private fun EmptyStoryCanvas(title: String, subtitle: String, onPick: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xFF151515)).clickable(onClick = onPick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                BasicText("+", style = TextStyle(Color.White, 34.sp, FontWeight.Light))
            }
            Spacer(Modifier.height(14.dp))
            BasicText(title, style = TextStyle(Color.White, 18.sp, FontWeight.SemiBold))
            Spacer(Modifier.height(4.dp))
            BasicText(subtitle, style = TextStyle(Color.White.copy(alpha = 0.62f), 13.sp))
        }
    }
}

@Composable
private fun CircleAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        BasicText(label, style = TextStyle(Color.White, 22.sp, FontWeight.Medium))
    }
}

@Composable
private fun StoryModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Color.White else Color.Black.copy(alpha = 0.48f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 8.dp)
    ) {
        BasicText(
            label,
            style = TextStyle(if (selected) Color.Black else Color.White, 13.sp, FontWeight.SemiBold)
        )
    }
}

@Composable
private fun SmallChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Color.White else Color.Black.copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        BasicText(
            label,
            style = TextStyle(if (selected) Color.Black else Color.White, 12.sp, FontWeight.Medium)
        )
    }
}

@Composable
private fun StoryInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(Color.White, 13.sp),
        cursorBrush = SolidColor(Color.White),
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.58f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    BasicText(placeholder, style = TextStyle(Color.White.copy(alpha = 0.5f), 13.sp))
                }
                innerTextField()
            }
        }
    )
}

private fun Context.resolveStoryMimeType(uri: Uri, storyType: String): String {
    val fallback = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
        ?.lowercase()
        ?.let(MimeTypeMap.getSingleton()::getMimeTypeFromExtension)
    val resolved = contentResolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase() ?: fallback
    val allowed = if (storyType == "VIDEO") {
        setOf("video/mp4", "video/webm", "video/quicktime")
    } else {
        setOf("image/jpeg", "image/png", "image/gif", "image/webp")
    }
    return resolved?.takeIf(allowed::contains)
        ?: throw IllegalArgumentException("Unsupported ${storyType.lowercase()} format")
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
