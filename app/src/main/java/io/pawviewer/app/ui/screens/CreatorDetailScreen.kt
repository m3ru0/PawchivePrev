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
import androidx.compose.ui.graphics.Color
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
import io.pawviewer.app.ui.theme.PawColors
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
        containerColor = PawColors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.detail?.summary?.name ?: "Creador",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge,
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
                                tint = if (isFavorite) PawColors.accent else PawColors.textPrimary,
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
                    containerColor = PawColors.background,
                    titleContentColor = PawColors.textPrimary,
                    navigationIconContentColor = PawColors.textPrimary,
                    actionIconContentColor = PawColors.textPrimary,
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
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    item {
                        Surface(
                            color = PawColors.card,
                            shape = RoundedCornerShape(22.dp),
                            border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = iconUrl,
                                        contentDescription = creator.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(74.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(PawColors.elevated),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(creator.name, style = MaterialTheme.typography.titleLarge, color = PawColors.textPrimary)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            ServiceBadge(creator.serviceLabel)
                                            if (creator.favoritedCount > 0) {
                                                Text("${creator.favoritedCount} favs", style = MaterialTheme.typography.bodySmall, color = PawColors.textMuted)
                                            }
                                        }
                                        if (!creator.publicId.isNullOrBlank() && !creator.publicId.equals(creator.name, true)) {
                                            Text("@${creator.publicId}", style = MaterialTheme.typography.bodySmall, color = PawColors.accentText)
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = viewModel::toggleFavorite,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isFavorite) PawColors.accent else PawColors.pillActive,
                                            contentColor = if (isFavorite) PawColors.onAccent else PawColors.onPillActive,
                                        ),
                                        shape = RoundedCornerShape(50),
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
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = PawColors.elevated,
                                                contentColor = PawColors.textPrimary,
                                            ),
                                            shape = RoundedCornerShape(50),
                                        ) {
                                            Icon(Icons.Filled.Collections, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Fancards", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (detail.linkedAccounts.isNotEmpty()) {
                                    val linkBg = if (PawColors.isDark) PawColors.elevated else PawColors.pillActive
                                    val linkFg = if (PawColors.isDark) PawColors.textPrimary else PawColors.onPillActive
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        detail.linkedAccounts.forEach { link ->
                                            Surface(
                                                color = linkBg,
                                                shape = RoundedCornerShape(50),
                                                border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
                                                modifier = Modifier.clickable { onOpenCreator(link.service, link.id) },
                                            ) {
                                                Text(
                                                    "${link.name} (${link.serviceLabel})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = linkFg,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                detail.announcements.firstOrNull()?.let { ann ->
                                    Surface(
                                        color = PawColors.background,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { expandAnnouncements = !expandAnnouncements },
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                "AVISO (${formatEpochDate(ann.addedMs)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PawColors.accentText,
                                            )
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = ann.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PawColors.textPrimary,
                                                maxLines = if (expandAnnouncements) Int.MAX_VALUE else 3,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                if (detail.tags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        detail.tags.take(12).forEach { tag ->
                                            Surface(
                                                color = PawColors.elevated,
                                                shape = RoundedCornerShape(50),
                                            ) {
                                                Text(
                                                    "#$tag",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PawColors.textPrimary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CreatorPostFilter.entries.forEach { f ->
                                val isSel = state.filter == f
                                FilterChip(
                                    selected = isSel,
                                    onClick = { viewModel.setFilter(f) },
                                    label = { Text(f.label) },
                                    shape = RoundedCornerShape(50),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PawColors.card,
                                        labelColor = PawColors.textPrimary,
                                        selectedContainerColor = PawColors.pillActive,
                                        selectedLabelColor = PawColors.onPillActive,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSel,
                                        borderColor = PawColors.stroke,
                                        selectedBorderColor = Color.Transparent,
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
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = PawColors.accent, modifier = Modifier.size(28.dp))
                            }
                        }
                    } else if (state.hasMore) {
                        item {
                            Button(
                                onClick = viewModel::loadMore,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.card,
                                    contentColor = PawColors.textPrimary,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Cargar más posts", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    state.fancards?.let { cards ->
        Dialog(
            onDismissRequest = viewModel::dismissFancards,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(color = PawColors.background, modifier = Modifier.fillMaxSize()) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PawColors.background)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("FANCARDS (${cards.size})", style = MaterialTheme.typography.titleLarge, color = PawColors.textPrimary)
                        IconButton(onClick = viewModel::dismissFancards) {
                            Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = PawColors.textPrimary)
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(cards) { card ->
                            AsyncImage(
                                model = card.url,
                                contentDescription = card.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.75f)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}
