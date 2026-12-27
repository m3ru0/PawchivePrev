package io.pawviewer.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.pawviewer.app.data.model.CreatorSummary
import io.pawviewer.app.data.model.PostSummary
import io.pawviewer.app.data.model.resolveMediaPath
import io.pawviewer.app.data.prefs.UserSettings
import io.pawviewer.app.ui.theme.BorderInk
import io.pawviewer.app.ui.theme.CharcoalElevated
import io.pawviewer.app.ui.theme.CharcoalSurface
import io.pawviewer.app.ui.theme.ForestGreen
import io.pawviewer.app.ui.theme.ForestGreenLight
import io.pawviewer.app.ui.theme.Terracotta
import io.pawviewer.app.ui.theme.TextPrimary
import io.pawviewer.app.ui.theme.TextSecondary
import io.pawviewer.app.ui.theme.WarmSand
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DISPLAY_DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("es", "CO"))

fun formatEpochDate(ms: Long): String {
    if (ms <= 0L) return ""
    return runCatching {
        DISPLAY_DATE_FMT.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    }.getOrDefault("")
}

@Composable
fun ServiceBadge(label: String, modifier: Modifier = Modifier) {
    val bg = when {
        label.contains("Fanbox", ignoreCase = true) -> Color(0xFF284B63)
        label.contains("Patreon", ignoreCase = true) -> Color(0xFF7D3425)
        else -> ForestGreen
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, BorderInk),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = WarmSand,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun MediaPill(icon: ImageVector, text: String, containerColor: Color = CharcoalElevated, contentColor: Color = TextPrimary) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, BorderInk),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(12.dp), tint = contentColor)
            Text(text = text, style = MaterialTheme.typography.labelSmall, color = contentColor, maxLines = 1)
        }
    }
}

@Composable
fun CreatorGridCard(
    creator: CreatorSummary,
    settings: UserSettings,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconUrl = resolveMediaPath(creator.iconPath, settings.normalizedBaseUrl, settings.imgUrl, settings.iconUrl)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = CharcoalSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, BorderInk),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(CharcoalElevated),
            ) {
                AsyncImage(
                    model = iconUrl,
                    contentDescription = creator.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                ServiceBadge(
                    label = creator.serviceLabel,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
                Surface(
                    color = if (isFavorite) Terracotta else Color(0xBB181818),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, BorderInk),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clickable(onClick = onToggleFavorite),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favorito",
                        tint = if (isFavorite) WarmSand else TextPrimary,
                        modifier = Modifier
                            .padding(5.dp)
                            .size(18.dp),
                    )
                }
            }
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Text(
                    text = creator.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val updated = formatEpochDate(creator.updatedMs)
                if (updated.isNotEmpty() || creator.favoritedCount > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            if (creator.favoritedCount > 0) append("${creator.favoritedCount} favs")
                            if (creator.favoritedCount > 0 && updated.isNotEmpty()) append(" · ")
                            if (updated.isNotEmpty()) append(updated)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun PostListCard(
    post: PostSummary,
    settings: UserSettings,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbUrl = resolveMediaPath(post.thumbnailPath, settings.normalizedBaseUrl, settings.imgUrl, settings.iconUrl)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = CharcoalSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, BorderInk),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 104.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CharcoalElevated),
            ) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = post.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (post.videoCount > 0) {
                    Surface(
                        color = Terracotta,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Tiene video",
                            tint = WarmSand,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ServiceBadge(label = post.serviceLabel)
                    val dateStr = formatEpochDate(post.dateMs)
                    if (dateStr.isNotEmpty()) {
                        Text(dateStr, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!post.creatorName.isNullOrBlank()) {
                    Text(
                        text = post.creatorName,
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmSand,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (post.previewText.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = post.previewText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (post.imageCount > 0) {
                            MediaPill(Icons.Filled.Image, "${post.imageCount}")
                        }
                        if (post.videoCount > 0) {
                            MediaPill(Icons.Filled.PlayArrow, "${post.videoCount}", Terracotta, WarmSand)
                        }
                        if (post.linkCount > 0) {
                            MediaPill(Icons.Filled.Link, "${post.linkCount}", ForestGreen, WarmSand)
                        }
                        if (post.zipCount > 0) {
                            MediaPill(Icons.Filled.FolderZip, "${post.zipCount}")
                        }
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favorito",
                            tint = if (isFavorite) Terracotta else TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingStateView(message: String = "Cargando…", modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(color = WarmSand, trackColor = CharcoalElevated)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}

@Composable
fun ErrorStateView(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.BrokenImage, contentDescription = null, tint = Terracotta, modifier = Modifier.size(44.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
            )
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreenLight, contentColor = WarmSand),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reintentar")
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = WarmSand)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}
