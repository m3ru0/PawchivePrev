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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.pawviewer.app.data.model.CreatorSummary
import io.pawviewer.app.data.model.PostSummary
import io.pawviewer.app.ui.components.CreatorGridCard
import io.pawviewer.app.ui.components.EmptyStateView
import io.pawviewer.app.ui.components.PostListCard
import io.pawviewer.app.ui.components.formatEpochDate
import io.pawviewer.app.ui.theme.Charcoal
import io.pawviewer.app.ui.theme.CharcoalElevated
import io.pawviewer.app.ui.theme.Linen
import io.pawviewer.app.ui.theme.LinenCard
import io.pawviewer.app.ui.theme.Terracotta
import io.pawviewer.app.ui.theme.TextMutedOnCharcoal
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
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var tabIndex by remember { mutableIntStateOf(0) }
    val isSynced = settings.accountLoggedIn && settings.lastSyncEpochMs > 0L
    val showSyncCard = isSyncing || !isSynced

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        containerColor = Linen,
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
                    .background(Linen)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("FAV", style = MaterialTheme.typography.headlineSmall, color = Charcoal)
                    Text("ORITOS", style = MaterialTheme.typography.headlineSmall, color = Terracotta)
                }

                // Tarjeta de sincronización: se oculta automáticamente cuando la cuenta ya está sincronizada
                AnimatedVisibility(
                    visible = showSyncCard,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Surface(
                        color = Charcoal,
                        shape = RoundedCornerShape(22.dp),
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
                                Icon(Icons.Filled.CloudSync, contentDescription = null, tint = Linen, modifier = Modifier.size(26.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (settings.accountLoggedIn) "Cuenta conectada" else "Sincronización con tu cuenta",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Linen,
                                    )
                                    Text(
                                        if (settings.lastSyncEpochMs > 0L) {
                                            "Última sinc.: ${formatEpochDate(settings.lastSyncEpochMs)} · ${settings.normalizedBaseUrl}"
                                        } else {
                                            "Guarda tus favoritos en tu cuenta y en local sin depender del dominio."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMutedOnCharcoal,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenLogin,
                                    colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated, contentColor = Linen),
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
                                    colors = ButtonDefaults.buttonColors(containerColor = Terracotta, contentColor = Linen),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Linen)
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

                // Tabs en píldoras
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf("Creadores (${creators.size})", "Posts (${posts.size})").forEachIndexed { idx, label ->
                        val selected = tabIndex == idx
                        Surface(
                            color = if (selected) Charcoal else LinenCard,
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
                                    color = if (selected) Linen else Charcoal,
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
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(creators, key = { it.key }) { entity ->
                            CreatorGridCard(
                                creator = CreatorSummary(
                                    service = entity.service,
                                    id = entity.creatorId,
                                    name = entity.name,
                                    publicId = entity.publicId,
                                    indexedMs = 0L,
                                    updatedMs = 0L,
                                    favoritedCount = -1,
                                ),
                                settings = settings,
                                isFavorite = true,
                                onClick = { onOpenCreator(entity.service, entity.creatorId) },
                                onToggleFavorite = { viewModel.removeCreator(entity) },
                            )
                        }
                    }
                }
            } else {
                if (posts.isEmpty()) {
                    EmptyStateView(
                        "Aún no tienes posts favoritos",
                        "Guarda posts con videos o galerías para volver rápido a ellos.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(posts, key = { it.key }) { entity ->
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
