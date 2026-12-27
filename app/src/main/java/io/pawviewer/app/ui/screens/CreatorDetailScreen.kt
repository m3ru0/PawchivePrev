package io.pawviewer.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.pawviewer.app.data.model.resolveMediaPath
import io.pawviewer.app.ui.components.EmptyStateView
import io.pawviewer.app.ui.components.ErrorStateView
import io.pawviewer.app.ui.components.LoadingStateView
import io.pawviewer.app.ui.components.PostListCard
import io.pawviewer.app.ui.components.ServiceBadge
import io.pawviewer.app.ui.components.formatEpochDate
import io.pawviewer.app.ui.theme.BorderInk
import io.pawviewer.app.ui.theme.CharcoalBg
import io.pawviewer.app.ui.theme.CharcoalElevated
import io.pawviewer.app.ui.theme.CharcoalSurface
import io.pawviewer.app.ui.theme.ForestGreen
import io.pawviewer.app.ui.theme.ForestGreenLight
import io.pawviewer.app.ui.theme.Terracotta
import io.pawviewer.app.ui.theme.TextPrimary
import io.pawviewer.app.ui.theme.TextSecondary
import io.pawviewer.app.ui.theme.WarmSand
import io.pawviewer.app.ui.viewmodel.CreatorDetailViewModel
import io.pawviewer.app.ui.viewmodel.CreatorPostFilter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreatorDetailScreen(
    viewModel: CreatorDetailViewModel,
    onBack: () -> Unit,
    onOpenCreator: (service: String, userId: String) -> Unit,
    onOpenPost: (service: String, userId: String, postId: String) -> Unit,
    onOpenWeb: (url: String, title: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val favPostKeys by viewModel.favPostKeys.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var expandAnnouncements by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= total - 4
        }
    }

    LaunchedEffect(shouldLoadMore, state.hasMore) {
        if (shouldLoadMore && state.hasMore) {
            viewModel.loadMore()
        }
    }

    Scaffold(
        containerColor = CharcoalBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.detail?.summary?.name ?: "Creador",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    state.detail?.summary?.let { creator ->
                        IconButton(onClick = viewModel::toggleFavorite) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorito",
                                tint = if (isFavorite) Terracotta else WarmSand,
                            )
                        }
                        IconButton(onClick = {
                            onOpenWeb("${settings.normalizedBaseUrl}/${creator.service}/user/${creator.id}", creator.name)
                        }) {
                            Icon(Icons.Filled.OpenInBrowser, contentDescription = "Abrir en WebView")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CharcoalSurface,
                    titleContentColor = WarmSand,
                    navigationIconContentColor = TextPrimary,
                    actionIconContentColor = TextPrimary,
                ),
            )
        },
    ) { padding ->
        when {
            state.isLoading -> LoadingStateView(modifier = Modifier.padding(padding))
            state.errorMessage != null -> ErrorStateView(state.errorMessage.orEmpty(), onRetry = viewModel::load, modifier = Modifier.padding(padding))
            state.detail != null -> {
                val detail = state.detail!!
                val creator = detail.summary
                val filteredPosts = remember(state.posts, state.filter) {
                    when (state.filter) {
                        CreatorPostFilter.ALL -> state.posts
                        CreatorPostFilter.VIDEO_OR_LINKS -> state.posts.filter { it.videoCount > 0 || it.linkCount > 0 }
                        CreatorPostFilter.IMAGES -> state.posts.filter { it.imageCount > 0 }
                    }
                }
                val iconUrl = resolveMediaPath(creator.iconPath, settings.normalizedBaseUrl, settings.imgUrl, settings.iconUrl)

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize().padding(padding),
                ) {
                    // Header Card
                    item {
                        Surface(
                            color = CharcoalSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, BorderInk),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = iconUrl,
                                        contentDescription = creator.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(CharcoalElevated),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(creator.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            ServiceBadge(creator.serviceLabel)
                                            if (creator.favoritedCount > 0) {
                                                Text("${creator.favoritedCount} favs", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                            }
                                        }
                                        if (!creator.publicId.isNullOrBlank() && !creator.publicId.equals(creator.name, true)) {
                                            Text("@${creator.publicId}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        }
                                    }
                                }

                                // Prominent Favorite button (prioritized per user decision)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = viewModel::toggleFavorite,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isFavorite) Terracotta else ForestGreenLight,
                                            contentColor = WarmSand,
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isFavorite) "En favoritos" else "Guardar favorito", fontWeight = FontWeight.Bold)
                                    }
                                    if (detail.hasFancards) {
                                        Button(
                                            onClick = viewModel::loadFancards,
                                            colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated, contentColor = WarmSand),
                                            shape = RoundedCornerShape(8.dp),
                                        ) {
                                            Icon(Icons.Filled.Collections, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Fancards")
                                        }
                                    }
                                }

                                // Linked accounts
                                if (detail.linkedAccounts.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        detail.linkedAccounts.forEach { link ->
                                            Surface(
                                                color = ForestGreen,
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(1.dp, BorderInk),
                                                modifier = Modifier.clickable { onOpenCreator(link.service, link.id) },
                                            ) {
                                                Text(
                                                    "${link.name} (${link.serviceLabel})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = WarmSand,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                // Latest announcement
                                detail.announcements.firstOrNull()?.let { ann ->
                                    Surface(
                                        color = CharcoalElevated,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, BorderInk),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { expandAnnouncements = !expandAnnouncements },
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                "Aviso (${formatEpochDate(ann.addedMs)})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = WarmSand,
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = ann.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = if (expandAnnouncements) Int.MAX_VALUE else 3,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                // Top tags
                                if (detail.tags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        detail.tags.take(12).forEach { tag ->
                                            Surface(
                                                color = CharcoalElevated,
                                                shape = RoundedCornerShape(6.dp),
                                            ) {
                                                Text(
                                                    "#$tag",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Filter chips
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CreatorPostFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = state.filter == f,
                                    onClick = { viewModel.setFilter(f) },
                                    label = { Text(f.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ForestGreenLight,
                                        selectedLabelColor = WarmSand,
                                    ),
                                )
                            }
                        }
                    }

                    if (filteredPosts.isEmpty()) {
                        item {
                            EmptyStateView(
                                "Sin posts para este filtro",
                                if (state.hasMore) "Desliza hacia abajo para cargar más publicaciones." else "Este creador no tiene más publicaciones aquí.",
                                modifier = Modifier.height(180.dp),
                            )
                        }
                    } else {
                        items(filteredPosts, key = { it.key }) { post ->
                            PostListCard(
                                post = post,
                                settings = settings,
                                isFavorite = post.key in favPostKeys,
                                onClick = { onOpenPost(post.service, post.userId, post.postId) },
                                onToggleFavorite = { viewModel.togglePostFavorite(post) },
                            )
                        }
                    }

                    if (state.isLoadingMore) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = WarmSand, modifier = Modifier.size(28.dp))
                            }
                        }
                    } else if (state.hasMore) {
                        item {
                            Button(
                                onClick = viewModel::loadMore,
                                colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated, contentColor = WarmSand),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Cargar más posts")
                            }
                        }
                    }
                }
            }
        }
    }

    // Fancards modal
    state.fancards?.let { cards ->
        Dialog(
            onDismissRequest = viewModel::dismissFancards,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(color = CharcoalBg, modifier = Modifier.fillMaxSize()) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().background(CharcoalSurface).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Fancards (${cards.size})", style = MaterialTheme.typography.titleLarge, color = WarmSand)
                        IconButton(onClick = viewModel::dismissFancards) {
                            Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = TextPrimary)
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(cards) { card ->
                            AsyncImage(
                                model = card.url,
                                contentDescription = card.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.75f)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}
