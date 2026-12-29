package io.pawviewer.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.pawviewer.app.data.model.resolveMediaPath
import io.pawviewer.app.ui.components.EmptyStateView
import io.pawviewer.app.ui.components.formatEpochDate
import io.pawviewer.app.ui.theme.PawColors
import io.pawviewer.app.ui.viewmodel.HistoryViewModel

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onOpenCreator: (service: String, userId: String) -> Unit,
    onOpenPost: (service: String, userId: String, postId: String) -> Unit,
) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = PawColors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PawColors.background)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("HIST", style = MaterialTheme.typography.headlineSmall, color = PawColors.textPrimary)
                    Text("ORIAL", style = MaterialTheme.typography.headlineSmall, color = PawColors.accentText)
                }
                if (history.isNotEmpty()) {
                    Surface(
                        color = PawColors.card,
                        shape = CircleShape,
                    ) {
                        IconButton(onClick = viewModel::clearAll, modifier = Modifier.size(38.dp)) {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = "Vaciar historial",
                                tint = PawColors.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (history.isEmpty()) {
                EmptyStateView("Historial vacío", "Los creadores y posts que abras aparecerán aquí.")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(history, key = { it.key }) { item ->
                        val thumb = resolveMediaPath(item.thumbnailPath, settings.normalizedBaseUrl, settings.imgUrl, settings.iconUrl)
                        Surface(
                            color = PawColors.card,
                            shape = RoundedCornerShape(18.dp),
                            border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (item.type == "post" && !item.postId.isNullOrBlank()) {
                                        onOpenPost(item.service, item.userId, item.postId)
                                    } else {
                                        onOpenCreator(item.service, item.userId)
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = thumb,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PawColors.elevated),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PawColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${if (item.type == "post") "Post" else "Creador"} · ${item.subtitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PawColors.accentText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        formatEpochDate(item.visitedAtMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PawColors.textMuted,
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteItem(item.key) }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Quitar",
                                        tint = PawColors.textMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
