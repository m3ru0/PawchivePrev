package io.pawviewer.app.ui.components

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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.pawviewer.app.data.model.CreatorSummary
import io.pawviewer.app.data.model.PostSummary
import io.pawviewer.app.data.model.resolveMediaPath
import io.pawviewer.app.data.prefs.UserSettings
import io.pawviewer.app.ui.theme.Charcoal
import io.pawviewer.app.ui.theme.Linen
import io.pawviewer.app.ui.theme.LinenCard
import io.pawviewer.app.ui.theme.LinenElevated
import io.pawviewer.app.ui.theme.Terracotta
import io.pawviewer.app.ui.theme.TerracottaDark
import io.pawviewer.app.ui.theme.TextMutedOnLinen
import io.pawviewer.app.ui.theme.TextOnLinen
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
        label.contains("Fanbox", ignoreCase = true) -> Charcoal
        label.contains("Patreon", ignoreCase = true) -> Terracotta
        else -> TerracottaDark
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = Linen,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun MediaPill(
    icon: ImageVector,
    text: String,
    containerColor: Color = LinenElevated,
    contentColor: Color = Charcoal,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(50),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
        color = LinenCard,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LinenElevated),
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
                    color = if (isFavorite) Terracotta else Linen.copy(alpha = 0.90f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(30.dp)
                        .clickable(onClick = onToggleFavorite),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favorito",
                            tint = if (isFavorite) Linen else Charcoal,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                Text(
                    text = creator.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextOnLinen,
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
                        color = TextMutedOnLinen,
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
        color = LinenCard,
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 104.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LinenElevated),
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
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(5.dp)
                            .size(22.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Tiene video",
                                tint = Linen,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ServiceBadge(label = post.serviceLabel)
                    val dateStr = formatEpochDate(post.dateMs)
                    if (dateStr.isNotEmpty()) {
                        Text(dateStr, style = MaterialTheme.typography.labelSmall, color = TextMutedOnLinen)
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextOnLinen,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!post.creatorName.isNullOrBlank()) {
                    Text(
                        text = post.creatorName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Terracotta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (post.previewText.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = post.previewText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMutedOnLinen,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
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
                            MediaPill(Icons.Filled.PlayArrow, "${post.videoCount}", Terracotta, Linen)
                        }
                        if (post.linkCount > 0) {
                            MediaPill(Icons.Filled.Link, "${post.linkCount}", Charcoal, Linen)
                        }
                        if (post.zipCount > 0) {
                            MediaPill(Icons.Filled.FolderZip, "${post.zipCount}")
                        }
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favorito",
                            tint = if (isFavorite) Terracotta else TextMutedOnLinen,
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
            CircularProgressIndicator(color = Terracotta, trackColor = LinenElevated)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = TextMutedOnLinen)
        }
    }
}

@Composable
fun ErrorStateView(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = LinenCard,
            shape = RoundedCornerShape(22.dp),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Filled.BrokenImage, contentDescription = null, tint = Terracotta, modifier = Modifier.size(42.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextOnLinen,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
                if (onRetry != null) {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = Charcoal, contentColor = Linen),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reintentar", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Charcoal, textAlign = TextAlign.Center)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextMutedOnLinen, textAlign = TextAlign.Center)
        }
    }
}
