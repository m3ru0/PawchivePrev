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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.pawviewer.app.data.model.ExploreFilter
import io.pawviewer.app.data.model.FavoritesFilterMode
import io.pawviewer.app.data.model.SearchMode
import io.pawviewer.app.data.model.SortOption
import io.pawviewer.app.data.model.TriStateFilter
import io.pawviewer.app.ui.components.CreatorGridCard
import io.pawviewer.app.ui.components.EmptyStateView
import io.pawviewer.app.ui.components.ErrorStateView
import io.pawviewer.app.ui.components.LoadingStateView
import io.pawviewer.app.ui.components.PostListCard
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
import io.pawviewer.app.ui.viewmodel.ExploreViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    onOpenCreator: (service: String, userId: String) -> Unit,
    onOpenPost: (service: String, userId: String, postId: String) -> Unit,
    onOpenLogin: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val favCreatorKeys by viewModel.favCreatorKeys.collectAsStateWithLifecycle()
    val favPostKeys by viewModel.favPostKeys.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboard = LocalSoftwareKeyboardController.current
    var showFilters by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    val shouldLoadMoreCreators by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 6
        }
    }
    val shouldLoadMorePosts by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 5
        }
    }

    LaunchedEffect(shouldLoadMoreCreators, state.filter.mode, state.hasMore) {
        if (state.filter.mode == SearchMode.CREATORS && shouldLoadMoreCreators && state.hasMore) {
            viewModel.loadNextPage()
        }
    }
    LaunchedEffect(shouldLoadMorePosts, state.filter.mode, state.hasMore) {
        if (state.filter.mode == SearchMode.POSTS && shouldLoadMorePosts && state.hasMore) {
            viewModel.loadNextPage()
        }
    }

    Scaffold(
        containerColor = CharcoalBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Top search & mode bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CharcoalSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "PAWVIEWER",
                        style = MaterialTheme.typography.headlineSmall,
                        color = WarmSand,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        color = CharcoalElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.5.dp, BorderInk),
                        modifier = Modifier.clickable { showFilters = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Filled.FilterList, contentDescription = "Filtros", tint = WarmSand, modifier = Modifier.size(18.dp))
                            Text("Filtros", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = {
                        Text(
                            if (state.filter.mode == SearchMode.CREATORS) "Buscar creador o ID…" else "Buscar en posts…",
                            color = TextSecondary,
                        )
                    },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = WarmSand) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = {
                                viewModel.onQueryChange("")
                                viewModel.submitSearch()
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "Limpiar", tint = TextSecondary)
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        viewModel.submitSearch()
                    }),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WarmSand,
                        unfocusedBorderColor = BorderInk,
                        focusedContainerColor = CharcoalBg,
                        unfocusedContainerColor = CharcoalBg,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SearchMode.entries.forEach { mode ->
                        val selected = state.filter.mode == mode
                        Surface(
                            color = if (selected) ForestGreenLight else CharcoalElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.5.dp, BorderInk),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { viewModel.setMode(mode) },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp),
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) WarmSand else TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.5.dp, color = BorderInk)

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                when {
                    state.isLoading -> LoadingStateView(
                        message = if (state.filter.mode == SearchMode.CREATORS) "Cargando creadores…" else "Buscando posts…"
                    )
                    state.errorMessage != null -> {
                        if (state.needsLoginForFilter) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(state.errorMessage.orEmpty(), color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = onOpenLogin,
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreenLight, contentColor = WarmSand),
                                ) {
                                    Text("Iniciar sesión en WebView")
                                }
                            }
                        } else {
                            ErrorStateView(state.errorMessage.orEmpty(), onRetry = { viewModel.loadFirstPage(false) })
                        }
                    }
                    state.filter.mode == SearchMode.CREATORS -> {
                        if (state.creators.isEmpty()) {
                            EmptyStateView("Sin creadores", "Prueba otra búsqueda o cambia los filtros.")
                        } else {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(state.creators, key = { it.key }) { creator ->
                                    CreatorGridCard(
                                        creator = creator,
                                        settings = settings,
                                        isFavorite = creator.key in favCreatorKeys,
                                        onClick = { onOpenCreator(creator.service, creator.id) },
                                        onToggleFavorite = { viewModel.toggleCreatorFavorite(creator) },
                                    )
                                }
                                if (state.isLoadingMore) {
                                    item(span = { GridItemSpan(2) }) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(color = WarmSand, modifier = Modifier.size(28.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (state.posts.isEmpty()) {
                            EmptyStateView("Sin posts", "No hay resultados con esos filtros.")
                        } else {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(state.posts, key = { it.key }) { post ->
                                    PostListCard(
                                        post = post,
                                        settings = settings,
                                        isFavorite = post.key in favPostKeys,
                                        onClick = { onOpenPost(post.service, post.userId, post.postId) },
                                        onToggleFavorite = { viewModel.togglePostFavorite(post) },
                                    )
                                }
                                if (state.isLoadingMore) {
                                    item {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(color = WarmSand, modifier = Modifier.size(28.dp))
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

    if (showFilters) {
        FilterSheet(
            initial = state.filter,
            onDismiss = { showFilters = false },
            onApply = {
                showFilters = false
                viewModel.applyFilter(it)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    initial: ExploreFilter,
    onDismiss: () -> Unit,
    onApply: (ExploreFilter) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Filtros de exploración", style = MaterialTheme.typography.titleLarge, color = WarmSand)
                TextButton(onClick = { draft = ExploreFilter(mode = draft.mode) }) {
                    Text("Restablecer", color = TextSecondary)
                }
            }

            // Services (Patreon & Pixiv Fanbox)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Servicios", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TriStateButton("Patreon", draft.patreon) {
                        draft = draft.copy(patreon = it)
                    }
                    TriStateButton("Pixiv Fanbox", draft.fanbox) {
                        draft = draft.copy(fanbox = it)
                    }
                }
                Text(
                    "Toca para alternar: Todos → Solo → Excluir",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            // Sort (Creators mode)
            if (draft.mode == SearchMode.CREATORS) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Ordenar creadores por", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        FilterChip(
                            selected = draft.ascending,
                            onClick = { draft = draft.copy(ascending = !draft.ascending) },
                            label = { Text(if (draft.ascending) "Ascendente" else "Descendente") },
                            leadingIcon = {
                                Icon(
                                    if (draft.ascending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ForestGreen,
                                selectedLabelColor = WarmSand,
                            ),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SortOption.entries.forEach { opt ->
                            FilterChip(
                                selected = draft.sort == opt,
                                onClick = { draft = draft.copy(sort = opt) },
                                label = { Text(opt.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ForestGreenLight,
                                    selectedLabelColor = WarmSand,
                                ),
                            )
                        }
                    }
                }
            }

            // Account Favorites filter
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Favoritos de cuenta", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FavoritesFilterMode.entries.forEach { favMode ->
                        FilterChip(
                            selected = draft.accountFavMode == favMode,
                            onClick = { draft = draft.copy(accountFavMode = favMode) },
                            label = { Text(favMode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Terracotta,
                                selectedLabelColor = WarmSand,
                            ),
                        )
                    }
                }
            }

            Button(
                onClick = { onApply(draft) },
                colors = ButtonDefaults.buttonColors(containerColor = ForestGreenLight, contentColor = WarmSand),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            ) {
                Text("Aplicar filtros", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TriStateButton(
    name: String,
    state: TriStateFilter,
    onChange: (TriStateFilter) -> Unit,
) {
    val next = when (state) {
        TriStateFilter.ANY -> TriStateFilter.INCLUDE
        TriStateFilter.INCLUDE -> TriStateFilter.EXCLUDE
        TriStateFilter.EXCLUDE -> TriStateFilter.ANY
    }
    val bg = when (state) {
        TriStateFilter.ANY -> CharcoalElevated
        TriStateFilter.INCLUDE -> ForestGreenLight
        TriStateFilter.EXCLUDE -> Terracotta
    }
    val badge = when (state) {
        TriStateFilter.ANY -> name
        TriStateFilter.INCLUDE -> "✓ $name"
        TriStateFilter.EXCLUDE -> "✕ $name"
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.5.dp, BorderInk),
        modifier = Modifier.clickable { onChange(next) },
    ) {
        Text(
            text = badge,
            color = if (state == TriStateFilter.ANY) TextPrimary else WarmSand,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
