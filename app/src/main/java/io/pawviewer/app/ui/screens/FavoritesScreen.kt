package io.pawviewer.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.OpenInBrowser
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.pawviewer.app.data.model.PostSummary
import io.pawviewer.app.data.model.serviceDisplayName
import io.pawviewer.app.ui.components.EmptyStateView
import io.pawviewer.app.ui.components.PostListCard
import io.pawviewer.app.ui.components.ServiceBadge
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
    var expandedGroups by remember { mutableStateOf(emptySet<String>()) }

    val postCountByCreator = remember(posts) {
        posts.groupingBy { "${it.service}:${it.userId}" }.eachCount()
    }

    val isSynced = settings.accountLoggedIn && settings.lastSyncEpochMs > 0L
    val showSyncCard = isSyncing || !isSynced

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val syncCardBg = if (PawColors.isDark) PawColors.card else Color(0xFF28282A)
    val syncCardFg = if (PawColors.isDark) PawColors.textPrimary else Color(0xFFF4EDDE)
    val syncCardMuted = if (PawColors.isDark) PawColors.textMuted else Color(0xFFC9C0AE)
    val syncSecondaryBtn = if (PawColors.isDark) PawColors.elevated else Color(0xFF3D3D41)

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
                        color = syncCardBg,
                        shape = RoundedCornerShape(22.dp),
                        border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Filled.CloudSync, contentDescription = null, tint = syncCardFg, modifier = Modifier.size(26.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (settings.accountLoggedIn) "Cuenta conectada" else "Sincronización con tu cuenta",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = syncCardFg,
                                    )
                                    Text(
                                        if (settings.lastSyncEpochMs > 0L) {
                                            "Última sinc.: ${formatEpochDate(settings.lastSyncEpochMs)} · ${settings.normalizedBaseUrl}"
                                        } else {
                                            "Guarda tus favoritos en tu cuenta y en local sin depender del dominio."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = syncCardMuted,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenLogin,
                                    colors = ButtonDefaults.buttonColors(containerColor = syncSecondaryBtn, contentColor = syncCardFg),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (settings.accountLoggedIn) "Cuenta" else "Iniciar sesión", maxLines = 1)
                                }
                                Button(
                                    onClick = viewModel::syncFromAccount,
                                    enabled = !isSyncing,
                                    colors = ButtonDefaults.buttonColors(containerColor = PawColors.accent, contentColor = PawColors.onAccent),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PawColors.onAccent)
                                    } else {
                                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(5.dp))
                                    Text("Sincronizar", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf(
                        "Por creador (${groupedPosts.size})",
                        "Creadores (${creators.size})",
                    ).forEachIndexed { idx, label ->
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
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (tabIndex == 0) {
                if (groupedPosts.isEmpty()) {
                    EmptyStateView(
                        "Aún no tienes posts favoritos",
                        "Guarda posts y aparecerán agrupados en lista por creador con su cantidad.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(groupedPosts, key = { it.key }) { group ->
                            val isExpanded = group.key in expandedGroups
                            Surface(
                                color = PawColors.card,
                                shape = RoundedCornerShape(18.dp),
                                border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedGroups = if (isExpanded) {
                                                    expandedGroups - group.key
                                                } else {
                                                    expandedGroups + group.key
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = group.creatorName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = PawColors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            ServiceBadge(label = serviceDisplayName(group.service))
                                        }

                                        Surface(
                                            color = PawColors.accent,
                                            shape = RoundedCornerShape(50),
                                        ) {
                                            Text(
                                                text = "${group.count} fav${if (group.count == 1) "" else "s"}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = PawColors.onAccent,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                maxLines = 1,
                                            )
                                        }

                                        IconButton(
                                            onClick = { onOpenCreator(group.service, group.userId) },
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.OpenInBrowser,
                                                contentDescription = "Abrir perfil",
                                                tint = PawColors.textMuted,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }

                                        Icon(
                                            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = if (isExpanded) "Ocultar posts" else "Ver posts",
                                            tint = PawColors.textPrimary,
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
                                                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            HorizontalDivider(color = PawColors.stroke.copy(alpha = 0.6f))
                                            group.posts.forEach { entity ->
                                                PostListCard(
                                                    post = PostSummary(
                                                        service = entity.service,
                                                        userId = entity.userId,
                                                        postId = entity.postId,
                                                        title = entity.title,
                                                        creatorName = entity.creatorName,
                                                        previewText = if (entity.syncedFromAccount) "Sincronizado de tu cuenta" else "",
                                                        tags = emptyList(),
                                                        dateMs = entity.publishedAtMs,
                                                        thumbnailPath = entity.thumbnailPath,
                                                        imageCount = entity.imageCount,
                                                        videoCount = entity.videoCount,
                                                        linkCount = entity.linkCount,
                                                        zipCount = 0,
                                                    ),
                                                    settings = settings,
                                                    isFavorite = true,
                                                    onClick = { onOpenPost(entity.service, entity.userId, entity.postId) },
                                                    onToggleFavorite = { viewModel.removePost(entity) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (creators.isEmpty()) {
                    EmptyStateView(
                        "Aún no tienes creadores favoritos",
                        "Pulsa el corazón en cualquier creador o sincroniza los de tu cuenta.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(creators, key = { it.key }) { entity ->
                            val savedPostsCount = postCountByCreator[entity.key] ?: 0
                            Surface(
                                color = PawColors.card,
                                shape = RoundedCornerShape(18.dp),
                                border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenCreator(entity.service, entity.creatorId) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = entity.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = PawColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        ServiceBadge(label = serviceDisplayName(entity.service))
                                    }

                                    Surface(
                                        color = if (savedPostsCount > 0) PawColors.accent else PawColors.elevated,
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Text(
                                            text = "$savedPostsCount fav${if (savedPostsCount == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (savedPostsCount > 0) PawColors.onAccent else PawColors.textMuted,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            maxLines = 1,
                                        )
                                    }

                                    IconButton(
                                        onClick = { viewModel.removeCreator(entity) },
                                        modifier = Modifier.size(34.dp),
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
            }
        }
    }
}
