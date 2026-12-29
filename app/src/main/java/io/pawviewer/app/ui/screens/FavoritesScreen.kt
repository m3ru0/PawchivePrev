package io.pawviewer.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.pawviewer.app.data.model.serviceDisplayName
import io.pawviewer.app.ui.components.EmptyStateView
import io.pawviewer.app.ui.components.MediaPill
import io.pawviewer.app.ui.components.formatEpochDate
import io.pawviewer.app.ui.theme.PawColors
import io.pawviewer.app.ui.viewmodel.FavoritesViewModel

@Composable
fun FavoritesScreen(
    viewModel: FavoritesViewModel,
    onOpenCreator: (service: String, userId: String) -> Unit,
    onOpenPost: (service: String, userId: String, postId: String) -> Unit,
    onOpenLogin: () -> Unit,
) {
    val creators by viewModel.creators.collectAsStateWithLifecycle()
    val posts by viewModel.posts.collectAsStateWithLifecycle()
    val groupedPosts by viewModel.groupedFavoritePosts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var tabIndex by remember { mutableIntStateOf(0) }
    var expandedGroupKeys by remember { mutableStateOf(emptySet<String>()) }

    val postCountByCreator = remember(posts) {
        posts.groupingBy { "${it.service}:${it.userId}" }.eachCount()
    }

    val isSynced = settings.accountLoggedIn && settings.lastSyncEpochMs > 0L
    val showSyncCard = isSyncing || !isSynced

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        containerColor = PawColors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PawColors.background)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("FAV", style = MaterialTheme.typography.headlineSmall, color = PawColors.textPrimary)
                    Text("ORITOS", style = MaterialTheme.typography.headlineSmall, color = PawColors.accentText)
                }

                AnimatedVisibility(
                    visible = showSyncCard,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Surface(
                        color = if (PawColors.isDark) PawColors.card else PawColors.pillActive,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val onCardColor = if (PawColors.isDark) PawColors.textPrimary else PawColors.onPillActive
                            val onCardMuted = if (PawColors.isDark) PawColors.textMuted else PawColors.onPillActive.copy(alpha = 0.78f)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Filled.CloudSync,
                                    contentDescription = null,
                                    tint = onCardColor,
                                    modifier = Modifier.size(26.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (settings.accountLoggedIn) "Cuenta conectada" else "Sincronización con tu cuenta",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = onCardColor,
                                    )
                                    Text(
                                        if (settings.lastSyncEpochMs > 0L) {
                                            "Última sinc.: ${formatEpochDate(settings.lastSyncEpochMs)} · ${settings.normalizedBaseUrl}"
                                        } else {
                                            "Guarda tus favoritos en tu cuenta y en local sin depender del dominio."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = onCardMuted,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenLogin,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (PawColors.isDark) PawColors.elevated else PawColors.onPillActive.copy(alpha = 0.16f),
                                        contentColor = onCardColor,
                                    ),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        if (settings.accountLoggedIn) "Cuenta" else "Iniciar sesión",
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                                Button(
                                    onClick = viewModel::syncFromAccount,
                                    enabled = !isSyncing,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PawColors.accent,
                                        contentColor = PawColors.onAccent,
                                    ),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = PawColors.onAccent,
                                        )
                                    } else {
                                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(5.dp))
                                    Text("Sincronizar", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf("Creadores (${creators.size})", "Posts (${posts.size})").forEachIndexed { idx, label ->
                        val selected = tabIndex == idx
                        Surface(
                            color = if (selected) PawColors.pillActive else PawColors.card,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { tabIndex = idx },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 9.dp),
                            ) {
                                Text(
                                    label.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) PawColors.onPillActive else PawColors.textPrimary,
                                )
                            }
                        }
                    }
                }
            }

            if (tabIndex == 0) {
                if (creators.isEmpty()) {
                    EmptyStateView(
                        "Aún no tienes creadores favoritos",
                        "Pulsa el corazón en cualquier creador o sincroniza los de tu cuenta.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(creators, key = { it.key }) { entity ->
                            val favCount = postCountByCreator[entity.key] ?: 0
                            Surface(
                                color = PawColors.card,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenCreator(entity.service, entity.creatorId) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entity.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = PawColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = serviceDisplayName(entity.service),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PawColors.textMuted,
                                            maxLines = 1,
                                        )
                                    }
                                    Surface(
                                        color = if (favCount > 0) PawColors.accent else PawColors.elevated,
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Text(
                                            text = "$favCount ${if (favCount == 1) "fav" else "favs"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (favCount > 0) PawColors.onAccent else PawColors.textMuted,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeCreator(entity) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Favorite,
                                            contentDescription = "Quitar de favoritos",
                                            tint = PawColors.accent,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (groupedPosts.isEmpty()) {
                    EmptyStateView(
                        "Aún no tienes posts favoritos",
                        "Guarda posts con videos o galerías para volver rápido a ellos.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(groupedPosts, key = { it.key }) { group ->
                            val isExpanded = group.key in expandedGroupKeys
                            Surface(
                                color = PawColors.card,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedGroupKeys = if (isExpanded) {
                                                    expandedGroupKeys - group.key
                                                } else {
                                                    expandedGroupKeys + group.key
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = group.creatorName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = PawColors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = serviceDisplayName(group.service),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PawColors.textMuted,
                                                maxLines = 1,
                                            )
                                        }
                                        Surface(
                                            color = PawColors.pillActive,
                                            shape = RoundedCornerShape(50),
                                        ) {
                                            Text(
                                                text = "${group.count} ${if (group.count == 1) "fav" else "favs"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PawColors.onPillActive,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = if (isExpanded) "Contraer" else "Expandir",
                                            tint = PawColors.textMuted,
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = isExpanded,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut(),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp)
                                                .padding(bottom = 10.dp),
                                        ) {
                                            HorizontalDivider(color = PawColors.stroke.copy(alpha = 0.6f))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End,
                                            ) {
                                                TextButton(
                                                    onClick = { onOpenCreator(group.service, group.userId) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                ) {
                                                    Text(
                                                        "Ver perfil",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = PawColors.accentText,
                                                    )
                                                }
                                            }
                                            group.posts.forEachIndexed { idx, post ->
                                                if (idx > 0) {
                                                    HorizontalDivider(
                                                        color = PawColors.stroke.copy(alpha = 0.35f),
                                                        modifier = Modifier.padding(vertical = 4.dp),
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            onOpenPost(post.service, post.userId, post.postId)
                                                        }
                                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Text(
                                                            text = post.title,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = PawColors.textPrimary,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        ) {
                                                            val dateStr = formatEpochDate(post.publishedAtMs)
                                                            if (dateStr.isNotEmpty()) {
                                                                Text(
                                                                    text = dateStr,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = PawColors.textMuted,
                                                                )
                                                            }
                                                            if (post.imageCount > 0) {
                                                                MediaPill(Icons.Filled.Image, "${post.imageCount}")
                                                            }
                                                            if (post.videoCount > 0) {
                                                                MediaPill(
                                                                    Icons.Filled.PlayArrow,
                                                                    "${post.videoCount}",
                                                                    PawColors.accent,
                                                                    PawColors.onAccent,
                                                                )
                                                            }
                                                            if (post.linkCount > 0) {
                                                                MediaPill(
                                                                    Icons.Filled.Link,
                                                                    "${post.linkCount}",
                                                                    PawColors.pillActive,
                                                                    PawColors.onPillActive,
                                                                )
                                                            }
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = { viewModel.removePost(post) },
                                                        modifier = Modifier.size(34.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Favorite,
                                                            contentDescription = "Quitar post favorito",
                                                            tint = PawColors.accent,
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
                }
            }
        }
    }
}
