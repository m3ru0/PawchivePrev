package io.pawviewer.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.pawviewer.app.data.local.FavoriteCreatorEntity
import io.pawviewer.app.data.local.FavoritePostEntity
import io.pawviewer.app.data.local.HistoryEntity
import io.pawviewer.app.data.model.CreatorDetail
import io.pawviewer.app.data.model.CreatorSummary
import io.pawviewer.app.data.model.ExploreFilter
import io.pawviewer.app.data.model.MediaImageItem
import io.pawviewer.app.data.model.PostDetail
import io.pawviewer.app.data.model.PostSummary
import io.pawviewer.app.data.model.SearchMode
import io.pawviewer.app.data.network.AuthRequiredException
import io.pawviewer.app.data.network.PawchiveClient
import io.pawviewer.app.data.prefs.PostDatePref
import io.pawviewer.app.data.prefs.ReaderMode
import io.pawviewer.app.data.prefs.UserSettings
import io.pawviewer.app.data.repository.PawchiveRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppViewModelFactory(private val repository: PawchiveRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(ExploreViewModel::class.java) -> ExploreViewModel(repository) as T
        modelClass.isAssignableFrom(FavoritesViewModel::class.java) -> FavoritesViewModel(repository) as T
        modelClass.isAssignableFrom(HistoryViewModel::class.java) -> HistoryViewModel(repository) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(repository) as T
        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}

data class ExploreUiState(
    val query: String = "",
    val filter: ExploreFilter = ExploreFilter(),
    val creators: List<CreatorSummary> = emptyList(),
    val posts: List<PostSummary> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val needsLoginForFilter: Boolean = false,
)

class ExploreViewModel(private val repository: PawchiveRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val settings: StateFlow<UserSettings> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val favCreatorKeys: StateFlow<Set<String>> = repository.favoriteCreatorKeysFlow
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val favPostKeys: StateFlow<Set<String>> = repository.favoritePostKeysFlow
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private var activeJob: Job? = null

    init {
        loadFirstPage(forceRefresh = false)
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
    }

    fun submitSearch() = loadFirstPage(forceRefresh = false)

    fun setMode(mode: SearchMode) {
        if (_uiState.value.filter.mode == mode) return
        _uiState.update { it.copy(filter = it.filter.copy(mode = mode)) }
        loadFirstPage(forceRefresh = false)
    }

    fun applyFilter(newFilter: ExploreFilter) {
        _uiState.update { it.copy(filter = newFilter) }
        loadFirstPage(forceRefresh = false)
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true) }
        loadFirstPage(forceRefresh = true)
    }

    fun loadFirstPage(forceRefresh: Boolean = false) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val state = _uiState.value
            _uiState.update {
                it.copy(
                    isLoading = !it.isRefreshing,
                    isLoadingMore = false,
                    errorMessage = null,
                    needsLoginForFilter = false,
                    page = 1,
                )
            }
            val result = runCatching {
                if (state.filter.mode == SearchMode.CREATORS) {
                    repository.searchCreators(1, state.query, state.filter, forceRefresh) to null
                } else {
                    null to repository.searchPosts(1, state.query, state.filter)
                }
            }
            result.onSuccess { (creatorPage, postPage) ->
                _uiState.update {
                    it.copy(
                        creators = creatorPage?.items ?: if (it.filter.mode == SearchMode.CREATORS) emptyList() else it.creators,
                        posts = postPage?.items ?: if (it.filter.mode == SearchMode.POSTS) emptyList() else it.posts,
                        hasMore = creatorPage?.hasMore ?: postPage?.hasMore ?: false,
                        page = 1,
                        isLoading = false,
                        isRefreshing = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = err.message ?: "Error al cargar",
                        needsLoginForFilter = err is AuthRequiredException,
                    )
                }
            }
        }
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        val nextPage = state.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            runCatching {
                if (state.filter.mode == SearchMode.CREATORS) {
                    repository.searchCreators(nextPage, state.query, state.filter, false) to null
                } else {
                    null to repository.searchPosts(nextPage, state.query, state.filter)
                }
            }.onSuccess { (creatorPage, postPage) ->
                _uiState.update {
                    it.copy(
                        creators = if (creatorPage != null) (it.creators + creatorPage.items).distinctBy { c -> c.key } else it.creators,
                        posts = if (postPage != null) (it.posts + postPage.items).distinctBy { p -> p.key } else it.posts,
                        hasMore = creatorPage?.hasMore ?: postPage?.hasMore ?: false,
                        page = nextPage,
                        isLoadingMore = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoadingMore = false) }
                _messages.tryEmit(err.message ?: "No se pudieron cargar más resultados")
            }
        }
    }

    fun toggleCreatorFavorite(creator: CreatorSummary) {
        viewModelScope.launch {
            val msg = repository.toggleCreatorFavorite(creator)
            _messages.tryEmit(msg)
        }
    }

    fun togglePostFavorite(post: PostSummary) {
        viewModelScope.launch {
            val msg = repository.togglePostFavorite(post)
            _messages.tryEmit(msg)
        }
    }
}

enum class CreatorPostFilter(val label: String) {
    ALL("Todos"),
    VIDEO_OR_LINKS("Videos / links"),
    IMAGES("Imágenes"),
}

data class CreatorDetailUiState(
    val detail: CreatorDetail? = null,
    val posts: List<PostSummary> = emptyList(),
    val offset: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val filter: CreatorPostFilter = CreatorPostFilter.ALL,
    val errorMessage: String? = null,
    val fancards: List<MediaImageItem>? = null,
    val loadingFancards: Boolean = false,
)

class CreatorDetailViewModel(
    private val repository: PawchiveRepository,
    private val service: String,
    private val userId: String,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CreatorDetailUiState())
    val uiState: StateFlow<CreatorDetailUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val settings: StateFlow<UserSettings> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val isFavorite: StateFlow<Boolean> = repository.observeIsCreatorFavorite("$service:$userId")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val favPostKeys: StateFlow<Set<String>> = repository.favoritePostKeysFlow
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val detail = repository.getCreatorDetail(service, userId)
                repository.recordCreatorVisit(detail.summary)
                val firstPage = repository.getCreatorPosts(service, userId, 0, detail.summary.name)
                detail to firstPage
            }.onSuccess { (detail, page) ->
                _uiState.update {
                    it.copy(
                        detail = detail,
                        posts = page.items,
                        offset = PawchiveClient.PAGE_POST_LIMIT,
                        hasMore = page.hasMore,
                        isLoading = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Error al cargar creador") }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            runCatching {
                repository.getCreatorPosts(service, userId, state.offset, state.detail?.summary?.name)
            }.onSuccess { page ->
                _uiState.update {
                    it.copy(
                        posts = (it.posts + page.items).distinctBy { p -> p.key },
                        offset = it.offset + PawchiveClient.PAGE_POST_LIMIT,
                        hasMore = page.hasMore,
                        isLoadingMore = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoadingMore = false) }
                _messages.tryEmit(err.message ?: "Error al cargar más posts")
            }
        }
    }

    fun setFilter(filter: CreatorPostFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun toggleFavorite() {
        val summary = _uiState.value.detail?.summary ?: return
        viewModelScope.launch {
            val msg = repository.toggleCreatorFavorite(summary)
            _messages.tryEmit(msg)
        }
    }

    fun togglePostFavorite(post: PostSummary) {
        viewModelScope.launch {
            val msg = repository.togglePostFavorite(post)
            _messages.tryEmit(msg)
        }
    }

    fun loadFancards() {
        viewModelScope.launch {
            _uiState.update { it.copy(loadingFancards = true) }
            runCatching { repository.getCreatorFancards(userId) }
                .onSuccess { list ->
                    _uiState.update { it.copy(fancards = list, loadingFancards = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(loadingFancards = false) }
                    _messages.tryEmit("No se pudieron cargar las fancards")
                }
        }
    }

    fun dismissFancards() {
        _uiState.update { it.copy(fancards = null) }
    }
}

data class PostDetailUiState(
    val detail: PostDetail? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

class PostDetailViewModel(
    private val repository: PawchiveRepository,
    private val service: String,
    private val userId: String,
    private val postId: String,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PostDetailUiState())
    val uiState: StateFlow<PostDetailUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val settings: StateFlow<UserSettings> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val isFavorite: StateFlow<Boolean> = repository.observeIsPostFavorite("$service:$userId:$postId")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { repository.getPostDetail(service, userId, postId) }
                .onSuccess { detail ->
                    repository.recordPostVisit(detail.summary)
                    _uiState.update { it.copy(detail = detail, isLoading = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Error al cargar el post") }
                }
        }
    }

    fun toggleFavorite() {
        val summary = _uiState.value.detail?.summary ?: return
        viewModelScope.launch {
            val msg = repository.togglePostFavorite(summary)
            _messages.tryEmit(msg)
        }
    }
}

class FavoritesViewModel(private val repository: PawchiveRepository) : ViewModel() {
    val creators: StateFlow<List<FavoriteCreatorEntity>> = repository.favoriteCreatorsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val posts: StateFlow<List<FavoritePostEntity>> = repository.favoritePostsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<UserSettings> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun syncFromAccount() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            repository.syncAccountFavorites()
                .onSuccess { summary ->
                    _messages.tryEmit(summary.message)
                }
                .onFailure { err ->
                    _messages.tryEmit(
                        if (err is AuthRequiredException) "Inicia sesión primero en la cuenta para sincronizar."
                        else "Error al sincronizar: ${err.message ?: "desconocido"}"
                    )
                }
            _isSyncing.value = false
        }
    }

    fun removeCreator(entity: FavoriteCreatorEntity) {
        viewModelScope.launch {
            val msg = repository.toggleCreatorFavorite(
                CreatorSummary(entity.service, entity.creatorId, entity.name, entity.publicId, 0L, 0L, 0)
            )
            _messages.tryEmit(msg)
        }
    }

    fun removePost(entity: FavoritePostEntity) {
        viewModelScope.launch {
            val msg = repository.togglePostFavorite(
                PostSummary(
                    service = entity.service,
                    userId = entity.userId,
                    postId = entity.postId,
                    title = entity.title,
                    creatorName = entity.creatorName,
                    previewText = "",
                    tags = emptyList(),
                    dateMs = entity.publishedAtMs,
                    thumbnailPath = entity.thumbnailPath,
                    imageCount = entity.imageCount,
                    videoCount = entity.videoCount,
                    linkCount = entity.linkCount,
                    zipCount = 0,
                )
            )
            _messages.tryEmit(msg)
        }
    }
}

class HistoryViewModel(private val repository: PawchiveRepository) : ViewModel() {
    val history: StateFlow<List<HistoryEntity>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<UserSettings> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    fun clearAll() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun deleteItem(key: String) {
        viewModelScope.launch { repository.deleteHistoryItem(key) }
    }
}

class SettingsViewModel(private val repository: PawchiveRepository) : ViewModel() {
    val settings: StateFlow<UserSettings> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun saveBaseUrl(raw: String) {
        viewModelScope.launch {
            repository.preferences.setBaseUrl(raw)
            repository.client.resetFileServerFlag()
            repository.clearSessionAndCache()
            repository.preferences.setSyncStatus(loggedIn = false)
            _messages.tryEmit("Dominio actualizado. Inicia sesión si quieres sincronizar tu cuenta en este dominio.")
        }
    }

    fun setUseLowResImg(v: Boolean) = viewModelScope.launch { repository.preferences.setUseLowResImg(v) }
    fun setFallbackLowResImg(v: Boolean) = viewModelScope.launch { repository.preferences.setFallbackLowResImg(v) }
    fun setIncludeZipImages(v: Boolean) = viewModelScope.launch { repository.preferences.setIncludeZipImages(v) }
    fun setShowFancards(v: Boolean) = viewModelScope.launch { repository.preferences.setShowFancards(v) }
    fun setPostDatePref(v: PostDatePref) = viewModelScope.launch { repository.preferences.setPostDatePref(v) }
    fun setCreatorPostPages(v: Int) = viewModelScope.launch { repository.preferences.setCreatorPostPages(v) }
    fun setReaderMode(v: ReaderMode) = viewModelScope.launch { repository.preferences.setReaderMode(v) }
    fun setAutoPlayVideos(v: Boolean) = viewModelScope.launch { repository.preferences.setAutoPlayVideos(v) }
    fun setSyncMutations(v: Boolean) = viewModelScope.launch { repository.preferences.setSyncMutationsToAccount(v) }

    fun syncAccountNow() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.syncAccountFavorites()
                .onSuccess { _messages.tryEmit(it.message) }
                .onFailure {
                    _messages.tryEmit(
                        if (it is AuthRequiredException) "No hay sesión activa. Inicia sesión en WebView."
                        else "Error: ${it.message ?: "desconocido"}"
                    )
                }
            _isBusy.value = false
        }
    }

    fun logoutAccount() {
        viewModelScope.launch {
            repository.client.cookieJar.clearCookiesForHost()
            repository.preferences.setSyncStatus(loggedIn = false)
            _messages.tryEmit("Sesión cerrada. Tus favoritos locales siguen intactos.")
        }
    }

    fun clearCache() {
        repository.client.clearHttpCache()
        repository.client.resetFileServerFlag()
        _messages.tryEmit("Caché de red limpiada")
    }

    suspend fun exportBackupJson(): String = repository.exportFavoritesJson()

    fun importBackupJson(raw: String) {
        viewModelScope.launch {
            repository.importFavoritesJson(raw)
                .onSuccess { _messages.tryEmit(it) }
                .onFailure { _messages.tryEmit("Archivo inválido: ${it.message}") }
        }
    }
}
