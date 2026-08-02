package com.kyant.backdrop.catalog.linkedin.posts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.kyant.backdrop.catalog.ui.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.catalog.linkedin.VormexSurfaceTone
import com.kyant.backdrop.catalog.linkedin.currentVormexAppearance
import com.kyant.backdrop.catalog.linkedin.vormexSurface

/**
 * Create post card shown at top of feed
 * Shows avatar + "What's on your mind, {firstName}?" → opens Create Post
 */
@Composable
fun CreatePostCard(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    userInitials: String,
    userAvatar: String? = null,
    userName: String,
    onCreatePost: () -> Unit,
    onPhotoClick: () -> Unit,
    onVideoClick: () -> Unit,
    onArticleClick: () -> Unit
) {
    val firstName = userName.split(" ").firstOrNull() ?: userName
    val appearance = currentVormexAppearance()
    
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .vormexSurface(
                backdrop = backdrop,
                tone = VormexSurfaceTone.Card,
                cornerRadius = 20.dp,
                blurRadius = 12.dp,
                lensRadius = 0.dp,
                lensDepth = 0.dp
            )
            .padding(12.dp)
    ) {
        val compactLayout = maxWidth < 360.dp

        Column(verticalArrangement = Arrangement.spacedBy(if (compactLayout) 8.dp else 10.dp)) {
            // Main input row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCreatePost),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // User avatar
                Box(
                    modifier = Modifier
                        .size(if (compactLayout) 38.dp else 42.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.8f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!userAvatar.isNullOrEmpty()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(userAvatar)
                                .crossfade(true)
                                .build(),
                            contentDescription = "Your profile",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        BasicText(
                            text = userInitials,
                            style = TextStyle(
                                color = Color.White,
                                fontSize = if (compactLayout) 13.sp else 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
                
                Spacer(modifier = Modifier.width(if (compactLayout) 8.dp else 10.dp))
                
                // Placeholder text input
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(appearance.inputColor)
                        .padding(
                            horizontal = if (compactLayout) 10.dp else 12.dp,
                            vertical = if (compactLayout) 8.dp else 10.dp
                        )
                ) {
                    BasicText(
                        text = "What's on your mind, $firstName?",
                        style = TextStyle(
                            color = contentColor.copy(alpha = 0.6f),
                            fontSize = if (compactLayout) 12.sp else 13.sp
                        ),
                        maxLines = 1
                    )
                }
            }
            
            // Divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(appearance.dividerColor)
            )
            
            // Quick action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                QuickActionButton(
                    icon = "📷",
                    label = "Photo",
                    contentColor = contentColor,
                    compactLayout = compactLayout,
                    onClick = onPhotoClick
                )
                QuickActionButton(
                    icon = "🎥",
                    label = "Video",
                    contentColor = contentColor,
                    compactLayout = compactLayout,
                    onClick = onVideoClick
                )
                QuickActionButton(
                    icon = "📝",
                    label = "Article",
                    contentColor = contentColor,
                    compactLayout = compactLayout,
                    onClick = onArticleClick
                )
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: String,
    label: String,
    contentColor: Color,
    compactLayout: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compactLayout) 7.dp else 9.dp,
                vertical = if (compactLayout) 5.dp else 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = icon,
            style = TextStyle(fontSize = if (compactLayout) 15.sp else 16.sp)
        )
        Spacer(modifier = Modifier.width(if (compactLayout) 4.dp else 5.dp))
        BasicText(
            text = label,
            style = TextStyle(
                color = contentColor.copy(alpha = 0.7f),
                fontSize = if (compactLayout) 11.sp else 12.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}
