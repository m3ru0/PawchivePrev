package io.pawviewer.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.ViewStream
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.pawviewer.app.data.model.ExternalLinkItem
import io.pawviewer.app.data.model.LinkHostType
import io.pawviewer.app.data.model.MediaImageItem
import io.pawviewer.app.data.model.MediaVideoItem
import io.pawviewer.app.data.network.ExternalVideoResolver
import io.pawviewer.app.data.network.MediaFireResolver
import io.pawviewer.app.data.network.MediaResolveResult
import io.pawviewer.app.data.network.PawchiveClient
import io.pawviewer.app.data.prefs.ReaderMode
import io.pawviewer.app.ui.components.EmptyStateView
import io.pawviewer.app.ui.components.ErrorStateView
import io.pawviewer.app.ui.components.LoadingStateView
import io.pawviewer.app.ui.components.MediaPill
import io.pawviewer.app.ui.components.MegaInlineSection
import io.pawviewer.app.ui.components.ServiceBadge
import io.pawviewer.app.ui.components.formatEpochDate
import io.pawviewer.app.ui.theme.PawColors
import io.pawviewer.app.ui.viewmodel.PostDetailViewModel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

private enum class PostSectionTab(val label: String) {
    ALL("Todo"),
    MEDIA_LINKS("Videos / Links"),
    IMAGES("Imágenes"),
}

private val INLINE_RESOLVABLE_HOSTS = setOf(
    LinkHostType.MEDIAFIRE,
    LinkHostType.DIRECT_VIDEO,
    LinkHostType.CATBOX,
    LinkHostType.DRIVE,
    LinkHostType.PIXELDRAIN,
    LinkHostType.GOFILE,
)

private data class InlineQueueItem(
    val id: String,
    val title: String,
    val originalUrl: String,
    val hostLabel: String,
    val hostType: LinkHostType,
    val isExternal: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PostDetailScreen(
    viewModel: PostDetailViewModel,
    okHttpClient: OkHttpClient,
    onBack: () -> Unit,
    onOpenCreator: (service: String, userId: String) -> Unit,
    onPlayVideo: (url: String, title: String, resolveExternal: Boolean) -> Unit,
    onOpenWeb: (url: String, title: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(PostSectionTab.ALL) }
    var readerHorizontal by remember(settings.readerMode) {
        mutableStateOf(settings.readerMode == ReaderMode.HORIZONTAL)
    }
    var zoomStartIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        containerColor = PawColors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.detail?.summary?.title ?: "Post",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (state.detail != null) {
                        IconButton(onClick = { readerHorizontal = !readerHorizontal }) {
                            Icon(
                                if (readerHorizontal) Icons.Filled.ViewStream else Icons.Filled.ViewCarousel,
                                contentDescription = "Cambiar modo lector",
                                tint = PawColors.textPrimary,
                            )
                        }
                        IconButton(onClick = viewModel::toggleFavorite) {
                            Icon(
                                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorito",
                                tint = if (isFavorite) PawColors.accent else PawColors.textPrimary,
                            )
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
            state.isLoading -> LoadingStateView("Cargando post…", modifier = Modifier.padding(padding))
            state.errorMessage != null -> ErrorStateView(
                state.errorMessage.orEmpty(),
                onRetry = viewModel::load,
                modifier = Modifier.padding(padding),
            )

            state.detail != null -> {
                val detail = state.detail!!
                val summary = detail.summary
                val hasVideosOrLinks = detail.videos.isNotEmpty() || detail.externalLinks.isNotEmpty()

                val videoQueue = remember(detail.videos, detail.externalLinks) {
                    val items = mutableListOf<InlineQueueItem>()
                    detail.videos.forEachIndexed { idx, video ->
                        items += InlineQueueItem(
                            id = "vid_${idx}_${video.url.trim()}",
                            title = video.name,
                            originalUrl = video.url,
                            hostLabel = video.extension.uppercase().ifBlank { "VIDEO" },
                            hostType = LinkHostType.DIRECT_VIDEO,
                            isExternal = false,
                        )
                    }
                    detail.externalLinks.forEachIndexed { idx, link ->
                        val effectiveHost = ExternalVideoResolver.inferHostType(link.url, link.hostType)
                        if (effectiveHost in INLINE_RESOLVABLE_HOSTS) {
                            items += InlineQueueItem(
                                id = "ext_${idx}_${link.url.trim()}",
                                title = link.label,
                                originalUrl = link.url,
                                hostLabel = effectiveHost.label,
                                hostType = effectiveHost,
                                isExternal = true,
                            )
                        }
                    }
                    items.distinctBy { it.originalUrl.trim() }
                }

                var activeQueueIndex by remember(summary.service, summary.userId, summary.postId) {
                    mutableIntStateOf(0)
                }
                var failedIds by remember(summary.service, summary.userId, summary.postId) {
                    mutableStateOf(emptySet<String>())
                }
                var errorById by remember(summary.service, summary.userId, summary.postId) {
                    mutableStateOf(emptyMap<String, String>())
                }
                var retryNonce by remember(summary.service, summary.userId, summary.postId) {
                    mutableIntStateOf(0)
                }
                var manualPlayRequested by remember(summary.service, summary.userId, summary.postId) {
                    mutableStateOf(false)
                }

                val safeIndex = if (videoQueue.isEmpty()) 0 else activeQueueIndex.coerceIn(0, videoQueue.lastIndex)
                val activeCandidate = videoQueue.getOrNull(safeIndex)

                fun selectQueueUrl(url: String) {
                    val targetIdx = videoQueue.indexOfFirst { it.originalUrl.trim() == url.trim() }
                    if (targetIdx >= 0) {
                        val targetId = videoQueue[targetIdx].id
                        failedIds = failedIds - targetId
                        errorById = errorById - targetId
                        activeQueueIndex = targetIdx
                        manualPlayRequested = true
                        retryNonce++
                        scope.launch { listState.animateScrollToItem(0) }
                    } else {
                        onPlayVideo(url, summary.title, true)
                    }
                }

                fun handleCandidateFailed(candidateId: String, reason: String) {
                    val updatedFailed = failedIds + candidateId
                    failedIds = updatedFailed
                    errorById = errorById + (candidateId to reason)

                    if (videoQueue.size > 1) {
                        val nextIdx = (1..videoQueue.lastIndex)
                            .map { offset -> (safeIndex + offset) % videoQueue.size }
                            .firstOrNull { idx -> videoQueue[idx].id !in updatedFailed }
                        if (nextIdx != null) {
                            activeQueueIndex = nextIdx
                        }
                    }
                }

                val creatorChipBg = if (PawColors.isDark) PawColors.elevated else PawColors.pillActive
                val creatorChipFg = if (PawColors.isDark) PawColors.textPrimary else PawColors.onPillActive

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .navigationBarsPadding(),
                ) {
                    if (activeCandidate != null) {
                        item(key = "inline_player") {
                            InlineQueuePlayerCard(
                                candidate = activeCandidate,
                                positionLabel = "${safeIndex + 1}/${videoQueue.size}",
                                hasMultiple = videoQueue.size > 1,
                                allFailed = failedIds.size >= videoQueue.size,
                                currentError = errorById[activeCandidate.id],
                                autoPlay = settings.autoPlayVideos || manualPlayRequested,
                                retryNonce = retryNonce,
                                okHttpClient = okHttpClient,
                                baseUrl = settings.normalizedBaseUrl,
                                onPrev = {
                                    if (videoQueue.size > 1) {
                                        val prev = if (safeIndex == 0) videoQueue.lastIndex else safeIndex - 1
                                        val id = videoQueue[prev].id
                                        failedIds = failedIds - id
                                        errorById = errorById - id
                                        activeQueueIndex = prev
                                        manualPlayRequested = true
                                        retryNonce++
                                    }
                                },
                                onNext = {
                                    if (videoQueue.size > 1) {
                                        val next = (safeIndex + 1) % videoQueue.size
                                        val id = videoQueue[next].id
                                        failedIds = failedIds - id
                                        errorById = errorById - id
                                        activeQueueIndex = next
                                        manualPlayRequested = true
                                        retryNonce++
                                    }
                                },
                                onRetry = {
                                    failedIds = failedIds - activeCandidate.id
                                    errorById = errorById - activeCandidate.id
                                    manualPlayRequested = true
                                    retryNonce++
                                },
                                onOpenFullscreen = {
                                    onPlayVideo(
                                        activeCandidate.originalUrl,
                                        activeCandidate.title,
                                        activeCandidate.isExternal,
                                    )
                                },
                                onOpenWeb = {
                                    onOpenWeb(activeCandidate.originalUrl, activeCandidate.title)
                                },
                                onCandidateFailed = { id, reason ->
                                    handleCandidateFailed(id, reason)
                                },
                            )
                        }
                    }

                    item {
                        Surface(
                            color = PawColors.card,
                            shape = RoundedCornerShape(22.dp),
                            border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ServiceBadge(summary.serviceLabel)
                                    val dateText = formatEpochDate(summary.dateMs)
                                    if (dateText.isNotEmpty()) {
                                        Text(
                                            dateText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PawColors.textMuted,
                                        )
                                    }
                                }
                                Text(
                                    summary.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = PawColors.textPrimary,
                                )

                                Surface(
                                    color = creatorChipBg,
                                    shape = RoundedCornerShape(50),
                                    border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
                                    modifier = Modifier.clickable { onOpenCreator(summary.service, summary.userId) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.Person,
                                            contentDescription = null,
                                            tint = creatorChipFg,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = summary.creatorName ?: "Ver creador #${summary.userId}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = creatorChipFg,
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (detail.images.isNotEmpty()) {
                                        MediaPill(Icons.Filled.Image, "${detail.images.size} imágenes")
                                    }
                                    if (detail.videos.isNotEmpty()) {
                                        MediaPill(
                                            Icons.Filled.PlayArrow,
                                            "${detail.videos.size} videos",
                                            PawColors.accent,
                                            PawColors.onAccent,
                                        )
                                    }
                                    if (detail.externalLinks.isNotEmpty()) {
                                        MediaPill(
                                            Icons.Filled.Link,
                                            "${detail.externalLinks.size} enlaces",
                                            PawColors.pillActive,
                                            PawColors.onPillActive,
                                        )
                                    }
                                    if (detail.zipCount > 0) {
                                        MediaPill(Icons.Filled.FolderZip, "${detail.zipCount} zip")
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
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
                                        Text(
                                            if (isFavorite) "En favoritos" else "Guardar favorito",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    Surface(
                                        color = PawColors.elevated,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clickable {
                                                val postUrl =
                                                    "${settings.normalizedBaseUrl}/${summary.service}/user/${summary.userId}/post/${summary.postId}"
                                                onOpenWeb(postUrl, summary.title)
                                            },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Filled.OpenInBrowser,
                                                contentDescription = "Abrir en web",
                                                tint = PawColors.textPrimary,
                                            )
                                        }
                                    }
                                }

                                if (summary.tags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        summary.tags.take(15).forEach { tag ->
                                            Surface(color = PawColors.elevated, shape = RoundedCornerShape(50)) {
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

                                if (detail.contentPlainText.isNotBlank()) {
                                    Surface(
                                        color = PawColors.background,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = detail.contentPlainText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = PawColors.textPrimary,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (hasVideosOrLinks || detail.images.isNotEmpty()) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PostSectionTab.entries.forEach { tab ->
                                    val isSel = activeTab == tab
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { activeTab = tab },
                                        label = { Text(tab.label, maxLines = 1, softWrap = false) },
                                        shape = RoundedCornerShape(50),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = PawColors.card,
                                            labelColor = PawColors.textPrimary,
                                            selectedContainerColor = if (tab == PostSectionTab.MEDIA_LINKS) {
                                                PawColors.accent
                                            } else {
                                                PawColors.pillActive
                                            },
                                            selectedLabelColor = if (tab == PostSectionTab.MEDIA_LINKS) {
                                                PawColors.onAccent
                                            } else {
                                                PawColors.onPillActive
                                            },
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

                    if (activeTab == PostSectionTab.ALL || activeTab == PostSectionTab.MEDIA_LINKS) {
                        if (detail.videos.isNotEmpty()) {
                            item {
                                Text(
                                    "VIDEOS ADJUNTOS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PawColors.accentText,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            itemsIndexed(detail.videos) { _, video ->
                                val isCurrent = activeCandidate?.originalUrl?.trim() == video.url.trim()
                                val isFailed = videoQueue.any {
                                    it.originalUrl.trim() == video.url.trim() && it.id in failedIds
                                }
                                AttachedVideoCard(
                                    video = video,
                                    isCurrent = isCurrent,
                                    isFailed = isFailed,
                                    onPlay = { selectQueueUrl(video.url) },
                                    onCopy = {
                                        copyToClipboard(context, video.url)
                                        scope.launch { snackbarHostState.showSnackbar("Enlace copiado") }
                                    },
                                    onOpenExternal = { openExternal(context, video.url) },
                                )
                            }
                        }
                        if (detail.externalLinks.isNotEmpty()) {
                            item {
                                Text(
                                    "ENLACES EXTERNOS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PawColors.accentText,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            itemsIndexed(detail.externalLinks) { _, link ->
                                val effectiveHost = ExternalVideoResolver.inferHostType(link.url, link.hostType)
                                val canPlayInline = effectiveHost in INLINE_RESOLVABLE_HOSTS
                                val isCurrent = activeCandidate?.originalUrl?.trim() == link.url.trim()
                                val isFailed = videoQueue.any {
                                    it.originalUrl.trim() == link.url.trim() && it.id in failedIds
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ExternalLinkCard(
                                        link = link,
                                        effectiveHost = effectiveHost,
                                        canPlayInline = canPlayInline,
                                        isCurrent = isCurrent,
                                        isFailed = isFailed,
                                        onPrimaryAction = {
                                            if (canPlayInline) {
                                                selectQueueUrl(link.url)
                                            } else {
                                                onOpenWeb(link.url, link.label)
                                            }
                                        },
                                        onOpenWeb = { onOpenWeb(link.url, link.label) },
                                        onCopy = {
                                            copyToClipboard(context, link.url)
                                            scope.launch { snackbarHostState.showSnackbar("Enlace copiado") }
                                        },
                                        onOpenExternal = { openExternal(context, link.url) },
                                    )
                                    if (effectiveHost == LinkHostType.MEGA) {
                                        MegaInlineSection(
                                            url = link.url,
                                            onOpenFullViewer = { onOpenWeb(link.url, link.label) },
                                        )
                                    }
                                }
                            }
                        }
                        if (activeTab == PostSectionTab.MEDIA_LINKS && !hasVideosOrLinks) {
                            item {
                                EmptyStateView(
                                    "Sin videos ni enlaces",
                                    "Este post no contiene archivos de video ni enlaces externos.",
                                    modifier = Modifier.height(140.dp),
                                )
                            }
                        }
                    }

                    if (detail.zipCount > 0 && !detail.zipImagesLoaded && activeTab != PostSectionTab.MEDIA_LINKS) {
                        item {
                            Surface(
                                color = if (PawColors.isDark) PawColors.elevated else PawColors.pillActive,
                                shape = RoundedCornerShape(16.dp),
                                border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    "Este post incluye ${detail.zipCount} archivo(s) .zip. Activa \"Leer imágenes dentro de .zip\" en Ajustes para verlas por rangos HTTP.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (PawColors.isDark) PawColors.textPrimary else PawColors.onPillActive,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    if (activeTab == PostSectionTab.ALL || activeTab == PostSectionTab.IMAGES) {
                        if (detail.images.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "GALERÍA (${detail.images.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PawColors.accentText,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Text(
                                        if (readerHorizontal) "Horizontal" else "Vertical",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PawColors.textMuted,
                                    )
                                }
                            }
                            if (readerHorizontal) {
                                item {
                                    HorizontalImageStrip(
                                        images = detail.images,
                                        onTapImage = { zoomStartIndex = it },
                                    )
                                }
                            } else {
                                itemsIndexed(detail.images) { index, img ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(PawColors.card)
                                            .clickable { zoomStartIndex = index },
                                    ) {
                                        AsyncImage(
                                            model = img.url,
                                            contentDescription = img.name ?: "Imagen ${index + 1}",
                                            contentScale = ContentScale.FillWidth,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Surface(
                                            color = Color(0xFF1A1A1D).copy(alpha = 0.82f),
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(10.dp),
                                        ) {
                                            Text(
                                                text = if (img.fromZip) {
                                                    "ZIP ${index + 1}/${detail.images.size}"
                                                } else {
                                                    "${index + 1}/${detail.images.size}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFF0E9DB),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (activeTab == PostSectionTab.IMAGES) {
                            item {
                                EmptyStateView(
                                    "Sin imágenes",
                                    "Este post no contiene imágenes adjuntas.",
                                    modifier = Modifier.height(140.dp),
                                )
                            }
                        }
                    }
                }

                zoomStartIndex?.let { startIdx ->
                    FullscreenImageViewerDialog(
                        images = detail.images,
                        initialPage = startIdx,
                        onDismiss = { zoomStartIndex = null },
                    )
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun InlineQueuePlayerCard(
    candidate: InlineQueueItem,
    positionLabel: String,
    hasMultiple: Boolean,
    allFailed: Boolean,
    currentError: String?,
    autoPlay: Boolean,
    retryNonce: Int,
    okHttpClient: OkHttpClient,
    baseUrl: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onOpenFullscreen: () -> Unit,
    onOpenWeb: () -> Unit,
    onCandidateFailed: (candidateId: String, reason: String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnFailed by rememberUpdatedState(onCandidateFailed)

    var isResolving by remember(candidate.id, retryNonce) { mutableStateOf(candidate.isExternal) }
    var resolvedStreamUrl by remember(candidate.id, retryNonce) {
        mutableStateOf(if (candidate.isExternal) null else candidate.originalUrl)
    }
    var resolvedHeaders by remember(candidate.id, retryNonce) {
        mutableStateOf(emptyMap<String, String>())
    }
    var displayTitle by remember(candidate.id, retryNonce) { mutableStateOf(candidate.title) }
    var hiddenFallbackUrl by remember(candidate.id, retryNonce) { mutableStateOf<String?>(null) }
    var pendingReason by remember(candidate.id, retryNonce) { mutableStateOf<String?>(null) }
    var localError by remember(candidate.id, retryNonce) { mutableStateOf<String?>(null) }
    var reportedFailure by remember(candidate.id, retryNonce) { mutableStateOf(false) }

    fun reportFailureOnce(reason: String) {
        localError = reason
        isResolving = false
        hiddenFallbackUrl = null
        resolvedStreamUrl = null
        if (!reportedFailure) {
            reportedFailure = true
            latestOnFailed(candidate.id, reason)
        }
    }

    LaunchedEffect(candidate.id, retryNonce) {
        if (!candidate.isExternal) {
            resolvedStreamUrl = candidate.originalUrl
            isResolving = false
            return@LaunchedEffect
        }

        isResolving = true
        localError = null
        hiddenFallbackUrl = null
        pendingReason = null
        resolvedHeaders = emptyMap()

        when (val res = ExternalVideoResolver.resolve(candidate.originalUrl, candidate.hostType)) {
            is MediaResolveResult.DirectStream -> {
                displayTitle = res.title.ifBlank { candidate.title }
                resolvedHeaders = res.headers
                resolvedStreamUrl = res.streamUrl
                isResolving = false
            }

            is MediaResolveResult.NotVideoFile -> {
                displayTitle = res.fileName
                reportFailureOnce(res.reason)
            }

            is MediaResolveResult.NeedsWebView -> {
                val canUseHiddenMf = candidate.hostType == LinkHostType.MEDIAFIRE &&
                    !res.reason.contains("contraseña", ignoreCase = true)
                if (canUseHiddenMf) {
                    pendingReason = res.reason
                    hiddenFallbackUrl = res.originalUrl
                    isResolving = true
                } else {
                    reportFailureOnce(res.reason)
                }
            }
        }
    }

    val nativeClient = remember(okHttpClient) {
        okHttpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
    val externalClient = remember {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val exoPlayer = remember(candidate.id, resolvedStreamUrl, resolvedHeaders, baseUrl, retryNonce) {
        val url = resolvedStreamUrl ?: return@remember null
        val activeClient = if (candidate.isExternal) externalClient else nativeClient
        val cleanBase = baseUrl.trimEnd('/')
        val effectiveHeaders = if (candidate.isExternal) {
            resolvedHeaders
        } else {
            buildMap<String, String> {
                put("Referer", "$cleanBase/")
                put("Origin", cleanBase)
                put("Accept", "*/*")
                putAll(resolvedHeaders)
            }
        }
        val userAgent = effectiveHeaders["User-Agent"]
            ?: if (candidate.isExternal) MediaFireResolver.DESKTOP_USER_AGENT
            else PawchiveClient.MOBILE_USER_AGENT
        val extraHeaders = effectiveHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

        val dataSourceFactory = OkHttpDataSource.Factory(activeClient)
            .setUserAgent(userAgent)
            .apply {
                if (extraHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(extraHeaders)
                }
            }

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(url))
                playWhenReady = autoPlay
                prepare()
            }
    }

    DisposableEffect(exoPlayer, candidate.id, retryNonce) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val httpCause = error.cause as? HttpDataSource.InvalidResponseCodeException
                val detailMsg = if (httpCause != null) {
                    val host = runCatching {
                        Uri.parse(resolvedStreamUrl ?: candidate.originalUrl).host.orEmpty()
                    }.getOrDefault("")
                    "HTTP ${httpCause.responseCode}" + if (host.isNotBlank()) " en $host" else ""
                } else {
                    error.errorCodeName
                }
                reportFailureOnce("No se pudo reproducir ($detailMsg)")
            }
        }
        exoPlayer?.addListener(listener)
        onDispose {
            exoPlayer?.removeListener(listener)
            exoPlayer?.release()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val overlayFg = Color(0xFFF0E9DB)
    val overlayMuted = Color(0xFFBDB4A4)
    val shownError = localError ?: currentError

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
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(color = PawColors.accent, shape = RoundedCornerShape(50)) {
                    Text(
                        text = if (hasMultiple) "${candidate.hostLabel} · $positionLabel" else candidate.hostLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = PawColors.onAccent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PawColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (hasMultiple) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "Anterior",
                            tint = PawColors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = "Siguiente",
                            tint = PawColors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(
                    onClick = {
                        exoPlayer?.pause()
                        onOpenFullscreen()
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Filled.Fullscreen,
                        contentDescription = "Pantalla completa",
                        tint = PawColors.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(PawColors.playerBg),
                contentAlignment = Alignment.Center,
            ) {
                val activeHiddenUrl = hiddenFallbackUrl
                if (activeHiddenUrl != null) {
                    key(candidate.id, retryNonce, activeHiddenUrl) {
                        HiddenMediaFireExtractor(
                            pageUrl = activeHiddenUrl,
                            onExtracted = { extractedUrl ->
                                val lastSegment = Uri.parse(extractedUrl).lastPathSegment.orEmpty()
                                val fileName = Uri.decode(lastSegment).takeIf { it.isNotBlank() }
                                val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
                                if (ext in MediaFireResolver.NON_VIDEO_EXT) {
                                    displayTitle = fileName ?: displayTitle
                                    reportFailureOnce("El enlace apunta a un archivo .$ext, no a un video.")
                                } else {
                                    if (!fileName.isNullOrBlank()) displayTitle = fileName
                                    hiddenFallbackUrl = null
                                    resolvedHeaders = MediaFireResolver.MEDIAFIRE_HEADERS
                                    resolvedStreamUrl = extractedUrl
                                    isResolving = false
                                }
                            },
                            onFailed = {
                                reportFailureOnce(
                                    pendingReason ?: "No se pudo extraer el enlace directo de MediaFire.",
                                )
                            },
                        )
                    }
                }

                when {
                    isResolving -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            CircularProgressIndicator(
                                color = PawColors.accent,
                                trackColor = Color(0xFF2E2E33),
                                modifier = Modifier.size(30.dp),
                            )
                            Text(
                                text = if (hiddenFallbackUrl != null) {
                                    "Extrayendo MediaFire (modo web)…"
                                } else {
                                    "Preparando ${candidate.hostLabel}…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = overlayFg,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    exoPlayer != null -> {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    keepScreenOn = true
                                    useController = true
                                    player = exoPlayer
                                }
                            },
                            update = { it.player = exoPlayer },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = if (allFailed && hasMultiple) {
                                    "Ningún enlace se pudo reproducir inline. ${shownError.orEmpty()}"
                                } else {
                                    shownError ?: "Enlace no disponible para reproducción directa."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = overlayMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onRetry,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF333338),
                                        contentColor = overlayFg,
                                    ),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reintentar", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                                }
                                Button(
                                    onClick = {
                                        exoPlayer?.pause()
                                        onOpenWeb()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PawColors.accent,
                                        contentColor = PawColors.onAccent,
                                    ),
                                ) {
                                    Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Visor web", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachedVideoCard(
    video: MediaVideoItem,
    isCurrent: Boolean,
    isFailed: Boolean,
    onPlay: () -> Unit,
    onCopy: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    Surface(
        color = PawColors.card,
        shape = RoundedCornerShape(20.dp),
        border = when {
            isCurrent -> BorderStroke(1.5.dp, PawColors.accent)
            PawColors.isDark -> BorderStroke(1.dp, PawColors.stroke)
            else -> null
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = PawColors.accent, shape = RoundedCornerShape(50)) {
                    Text(
                        video.extension.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = PawColors.onAccent,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Text(
                    video.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = PawColors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (isCurrent || isFailed) {
                Text(
                    text = if (isFailed) "Falló la reproducción — pulsa para reintentar" else "Activo en el reproductor superior",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isFailed) PawColors.accentText else PawColors.success,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPlay,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PawColors.accent,
                        contentColor = PawColors.onAccent,
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (isCurrent && !isFailed) "Ver arriba" else "Reproducir",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar URL", tint = PawColors.textPrimary)
                }
                IconButton(onClick = onOpenExternal, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Externo", tint = PawColors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun ExternalLinkCard(
    link: ExternalLinkItem,
    effectiveHost: LinkHostType,
    canPlayInline: Boolean,
    isCurrent: Boolean,
    isFailed: Boolean,
    onPrimaryAction: () -> Unit,
    onOpenWeb: () -> Unit,
    onCopy: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    val (badgeBg, badgeFg) = when {
        canPlayInline -> PawColors.accent to PawColors.onAccent
        effectiveHost == LinkHostType.MEGA -> PawColors.accentDark to PawColors.onAccent
        PawColors.isDark -> Color(0xFF3A3A40) to PawColors.textPrimary
        else -> PawColors.pillActive to PawColors.onPillActive
    }
    val actionLabel = when {
        canPlayInline && isCurrent && !isFailed -> "Ver arriba"
        canPlayInline -> "Reproducir"
        effectiveHost == LinkHostType.MEGA -> "Visor MEGA"
        else -> "Abrir visor"
    }

    Surface(
        color = PawColors.card,
        shape = RoundedCornerShape(20.dp),
        border = when {
            isCurrent -> BorderStroke(1.5.dp, PawColors.accent)
            PawColors.isDark -> BorderStroke(1.dp, PawColors.stroke)
            else -> null
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = badgeBg, shape = RoundedCornerShape(50)) {
                    Text(
                        effectiveHost.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Text(
                    link.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = PawColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                link.url,
                style = MaterialTheme.typography.bodySmall,
                color = PawColors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isCurrent || isFailed) {
                Text(
                    text = if (isFailed) "Falló al resolver/reproducir — puedes reintentar o abrir en web" else "Activo en el reproductor superior",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isFailed) PawColors.accentText else PawColors.success,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPrimaryAction,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = badgeBg, contentColor = badgeFg),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        if (canPlayInline) Icons.Filled.PlayArrow else Icons.Filled.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        actionLabel,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (canPlayInline) {
                    IconButton(onClick = onOpenWeb, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = "Visor Web", tint = PawColors.textPrimary)
                    }
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar", tint = PawColors.textPrimary)
                }
                IconButton(onClick = onOpenExternal, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.Link, contentDescription = "Abrir fuera", tint = PawColors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun HorizontalImageStrip(
    images: List<MediaImageItem>,
    onTapImage: (Int) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { images.size })
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(PawColors.playerBg),
        ) { page ->
            AsyncImage(
                model = images[page].url,
                contentDescription = images[page].name ?: "Página ${page + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onTapImage(page) },
            )
        }
        Text(
            text = "Página ${pagerState.currentPage + 1} de ${images.size} (toca para zoom)",
            style = MaterialTheme.typography.bodySmall,
            color = PawColors.textMuted,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun FullscreenImageViewerDialog(
    images: List<MediaImageItem>,
    initialPage: Int,
    onDismiss: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { images.size })
    val barFg = Color(0xFFF0E9DB)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                ZoomableImagePage(image = images[page])
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color(0xFF1A1A1D).copy(alpha = 0.80f))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${pagerState.currentPage + 1} / ${images.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = barFg,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = barFg)
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ZoomableImagePage(image: MediaImageItem) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = if (nextScale > 1f) offset + panChange else Offset.Zero
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1.1f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        scale = 2.5f
                    }
                })
            }
            .transformable(state = transformState, canPan = { _ -> scale > 1.01f }),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = image.url,
            contentDescription = image.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Enlace", text))
}

private fun openExternal(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
