package io.pawviewer.app.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.pawviewer.app.R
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
import io.pawviewer.app.ui.theme.PawColors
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

    val searchBg = if (PawColors.isDark) PawColors.elevated else PawColors.pillActive
    val searchFg = if (PawColors.isDark) PawColors.textPrimary else PawColors.onPillActive
    val searchMuted = if (PawColors.isDark) PawColors.textMuted else Color(0xFFC9C0AE)
    val searchBorder = if (PawColors.isDark) PawColors.stroke else Color.Transparent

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
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_paw_cat_mark),
                            contentDescription = "PawViewer",
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "PAW",
                            style = MaterialTheme.typography.headlineSmall,
                            color = PawColors.textPrimary,
                        )
                        Text(
                            text = "VIEWER",
                            style = MaterialTheme.typography.headlineSmall,
                            color = PawColors.accentText,
                        )
                    }
                    Surface(
                        color = PawColors.card,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable { showFilters = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                Icons.Filled.FilterList,
                                contentDescription = "Filtros",
                                tint = PawColors.textPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text("Filtros", style = MaterialTheme.typography.labelMedium, color = PawColors.textPrimary)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = {
                        Text(
                            if (state.filter.mode == SearchMode.CREATORS) "Buscar creador o ID…" else "Buscar en posts…",
                            color = searchMuted,
                        )
                    },
                    singleLine = true,
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.query.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        viewModel.onQueryChange("")
                                        viewModel.submitSearch()
                                    },
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Limpiar", tint = searchMuted)
                                }
                            }
                            IconButton(
                                onClick = {
                                    keyboard?.hide()
                                    viewModel.submitSearch()
                                },
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = "Buscar", tint = searchFg)
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        viewModel.submitSearch()
                    }),
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = searchBorder,
                        unfocusedBorderColor = searchBorder,
                        focusedContainerColor = searchBg,
                        unfocusedContainerColor = searchBg,
                        focusedTextColor = searchFg,
                        unfocusedTextColor = searchFg,
                        cursorColor = searchFg,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SearchMode.entries.forEach { mode ->
                        val selected = state.filter.mode == mode
                        Surface(
                            color = if (selected) PawColors.pillActive else PawColors.card,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { viewModel.setMode(mode) },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 9.dp),
                            ) {
                                Text(
                                    text = mode.label.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) PawColors.onPillActive else PawColors.textPrimary,
                                )
                            }
                        }
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    state.isLoading -> LoadingStateView(
                        message = if (state.filter.mode == SearchMode.CREATORS) "Cargando creadores…" else "Buscando posts…"
                    )
                    state.errorMessage != null -> {
                        if (state.needsLoginForFilter) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    state.errorMessage.orEmpty(),
                                    color = PawColors.textPrimary,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = onOpenLogin,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PawColors.accent,
                                        contentColor = PawColors.onAccent,
                                    ),
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Text("Iniciar sesión en WebView", fontWeight = FontWeight.Bold)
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
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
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
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(color = PawColors.accent, modifier = Modifier.size(28.dp))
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
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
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
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(color = PawColors.accent, modifier = Modifier.size(28.dp))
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
        containerColor = PawColors.surface,
        contentColor = PawColors.textPrimary,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("FILTROS", style = MaterialTheme.typography.titleLarge, color = PawColors.textPrimary)
                TextButton(onClick = { draft = ExploreFilter(mode = draft.mode) }) {
                    Text("Restablecer", color = PawColors.accentText, fontWeight = FontWeight.Bold)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Servicios", style = MaterialTheme.typography.titleSmall, color = PawColors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TriStateButton("Patreon", draft.patreon) { draft = draft.copy(patreon = it) }
                    TriStateButton("Pixiv Fanbox", draft.fanbox) { draft = draft.copy(fanbox = it) }
                }
                Text(
                    "Toca para alternar: Todos → Solo → Excluir",
                    style = MaterialTheme.typography.bodySmall,
                    color = PawColors.textMuted,
                )
            }

            if (draft.mode == SearchMode.CREATORS) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Ordenar creadores por", style = MaterialTheme.typography.titleSmall, color = PawColors.textPrimary)
                        FilterChip(
                            selected = draft.ascending,
                            onClick = { draft = draft.copy(ascending = !draft.ascending) },
                            label = { Text(if (draft.ascending) "Ascendente" else "Descendente") },
                            shape = RoundedCornerShape(50),
                            leadingIcon = {
                                Icon(
                                    if (draft.ascending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PawColors.elevated,
                                labelColor = PawColors.textPrimary,
                                iconColor = PawColors.textPrimary,
                                selectedContainerColor = PawColors.pillActive,
                                selectedLabelColor = PawColors.onPillActive,
                                selectedLeadingIconColor = PawColors.onPillActive,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = draft.ascending,
                                borderColor = PawColors.stroke,
                                selectedBorderColor = Color.Transparent,
                            ),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SortOption.entries.forEach { opt ->
                            val isSel = draft.sort == opt
                            FilterChip(
                                selected = isSel,
                                onClick = { draft = draft.copy(sort = opt) },
                                label = { Text(opt.label) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = PawColors.elevated,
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
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Favoritos de cuenta", style = MaterialTheme.typography.titleSmall, color = PawColors.textPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FavoritesFilterMode.entries.forEach { favMode ->
                        val isSel = draft.accountFavMode == favMode
                        FilterChip(
                            selected = isSel,
                            onClick = { draft = draft.copy(accountFavMode = favMode) },
                            label = { Text(favMode.label) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PawColors.elevated,
                                labelColor = PawColors.textPrimary,
                                selectedContainerColor = PawColors.accent,
                                selectedLabelColor = PawColors.onAccent,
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

            Button(
                onClick = { onApply(draft) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PawColors.accent,
                    contentColor = PawColors.onAccent,
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
            ) {
                Text("Aplicar filtros", fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 4.dp))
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
    val (bg, fg) = when (state) {
        TriStateFilter.ANY -> PawColors.elevated to PawColors.textPrimary
        TriStateFilter.INCLUDE -> PawColors.pillActive to PawColors.onPillActive
        TriStateFilter.EXCLUDE -> PawColors.accent to PawColors.onAccent
    }
    val badge = when (state) {
        TriStateFilter.ANY -> name
        TriStateFilter.INCLUDE -> "✓ $name"
        TriStateFilter.EXCLUDE -> "✕ $name"
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = Modifier.clickable { onChange(next) },
    ) {
        Text(
            text = badge,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}
