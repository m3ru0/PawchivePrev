package io.pawviewer.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.pawviewer.app.data.model.ExternalLinkItem
import io.pawviewer.app.data.model.LinkHostType
import io.pawviewer.app.data.model.MediaImageItem
import io.pawviewer.app.data.model.MediaVideoItem
import io.pawviewer.app.data.prefs.ReaderMode
import io.pawviewer.app.ui.components.EmptyStateView
import io.pawviewer.app.ui.components.ErrorStateView
import io.pawviewer.app.ui.components.LoadingStateView
import io.pawviewer.app.ui.components.MediaPill
import io.pawviewer.app.ui.components.ServiceBadge
import io.pawviewer.app.ui.components.formatEpochDate
import io.pawviewer.app.ui.theme.Charcoal
import io.pawviewer.app.ui.theme.Linen
import io.pawviewer.app.ui.theme.LinenCard
import io.pawviewer.app.ui.theme.LinenElevated
import io.pawviewer.app.ui.theme.LinenStroke
import io.pawviewer.app.ui.theme.Terracotta
import io.pawviewer.app.ui.theme.TerracottaDark
import io.pawviewer.app.ui.theme.TextMutedOnLinen
import io.pawviewer.app.ui.theme.TextOnLinen
import io.pawviewer.app.ui.viewmodel.PostDetailViewModel

private enum class PostSectionTab(val label: String) {
    ALL("Todo"),
    MEDIA_LINKS("Videos / Links"),
    IMAGES("Imágenes"),
}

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

    var activeTab by remember { mutableStateOf(PostSectionTab.ALL) }
    var readerHorizontal by remember(settings.readerMode) {
        mutableStateOf(settings.readerMode == ReaderMode.HORIZONTAL)
    }
    var zoomStartIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        containerColor = Linen,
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
                                tint = Charcoal,
                            )
                        }
                        IconButton(onClick = viewModel::toggleFavorite) {
                            Icon(
                                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorito",
                                tint = if (isFavorite) Terracotta else Charcoal,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Linen,
                    titleContentColor = Charcoal,
                    navigationIconContentColor = Charcoal,
                    actionIconContentColor = Charcoal,
                ),
            )
        },
    ) { padding ->
        when {
            state.isLoading -> LoadingStateView("Cargando post…", modifier = Modifier.padding(padding))
            state.errorMessage != null -> ErrorStateView(state.errorMessage.orEmpty(), onRetry = viewModel::load, modifier = Modifier.padding(padding))
            state.detail != null -> {
                val detail = state.detail!!
                val summary = detail.summary
                val hasVideosOrLinks = detail.videos.isNotEmpty() || detail.externalLinks.isNotEmpty()

                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    item {
                        Surface(
                            color = LinenCard,
                            shape = RoundedCornerShape(22.dp),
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
                                        Text(dateText, style = MaterialTheme.typography.bodySmall, color = TextMutedOnLinen)
                                    }
                                }
                                Text(summary.title, style = MaterialTheme.typography.titleLarge, color = TextOnLinen)

                                Surface(
                                    color = Charcoal,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable { onOpenCreator(summary.service, summary.userId) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Filled.Person, contentDescription = null, tint = Linen, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = summary.creatorName ?: "Ver creador #${summary.userId}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Linen,
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (detail.images.isNotEmpty()) MediaPill(Icons.Filled.Image, "${detail.images.size} imágenes")
                                    if (detail.videos.isNotEmpty()) MediaPill(Icons.Filled.PlayArrow, "${detail.videos.size} videos", Terracotta, Linen)
                                    if (detail.externalLinks.isNotEmpty()) MediaPill(Icons.Filled.Link, "${detail.externalLinks.size} enlaces", Charcoal, Linen)
                                    if (detail.zipCount > 0) MediaPill(Icons.Filled.FolderZip, "${detail.zipCount} zip")
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Button(
                                        onClick = viewModel::toggleFavorite,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isFavorite) Terracotta else Charcoal,
                                            contentColor = Linen,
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
                                    Surface(
                                        color = LinenElevated,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clickable {
                                                val postUrl = "${settings.normalizedBaseUrl}/${summary.service}/user/${summary.userId}/post/${summary.postId}"
                                                onOpenWeb(postUrl, summary.title)
                                            },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.OpenInBrowser, contentDescription = "Abrir en web", tint = Charcoal)
                                        }
                                    }
                                }

                                if (summary.tags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        summary.tags.take(15).forEach { tag ->
                                            Surface(color = LinenElevated, shape = RoundedCornerShape(50)) {
                                                Text(
                                                    "#$tag",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Charcoal,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                if (detail.contentPlainText.isNotBlank()) {
                                    Surface(
                                        color = Linen,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = detail.contentPlainText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextOnLinen,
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
                                        label = { Text(tab.label) },
                                        shape = RoundedCornerShape(50),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = LinenCard,
                                            labelColor = Charcoal,
                                            selectedContainerColor = if (tab == PostSectionTab.MEDIA_LINKS) Terracotta else Charcoal,
                                            selectedLabelColor = Linen,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSel,
                                            borderColor = LinenStroke,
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
                                    color = Terracotta,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            itemsIndexed(detail.videos) { _, video ->
                                AttachedVideoCard(
                                    video = video,
                                    onPlay = { onPlayVideo(video.url, video.name, false) },
                                    onCopy = { copyToClipboard(context, video.url) },
                                    onOpenExternal = { openExternal(context, video.url) },
                                )
                            }
                        }
                        if (detail.externalLinks.isNotEmpty()) {
                            item {
                                Text(
                                    "ENLACES EXTERNOS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Terracotta,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            itemsIndexed(detail.externalLinks) { _, link ->
                                ExternalLinkCard(
                                    link = link,
                                    onPrimaryAction = {
                                        when (link.hostType) {
                                            LinkHostType.MEDIAFIRE -> onPlayVideo(link.url, link.label, true)
                                            LinkHostType.DIRECT_VIDEO, LinkHostType.CATBOX -> onPlayVideo(link.url, link.label, false)
                                            else -> onOpenWeb(link.url, link.label)
                                        }
                                    },
                                    onOpenWeb = { onOpenWeb(link.url, link.label) },
                                    onCopy = { copyToClipboard(context, link.url) },
                                    onOpenExternal = { openExternal(context, link.url) },
                                )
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
                                color = Charcoal,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    "Este post incluye ${detail.zipCount} archivo(s) .zip. Activa \"Leer imágenes dentro de .zip\" en Ajustes para verlas por rangos HTTP.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Linen,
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
                                        color = Terracotta,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Text(
                                        if (readerHorizontal) "Horizontal" else "Vertical",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMutedOnLinen,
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
                                            .background(LinenCard)
                                            .clickable { zoomStartIndex = index },
                                    ) {
                                        AsyncImage(
                                            model = img.url,
                                            contentDescription = img.name ?: "Imagen ${index + 1}",
                                            contentScale = ContentScale.FillWidth,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Surface(
                                            color = Charcoal.copy(alpha = 0.85f),
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(10.dp),
                                        ) {
                                            Text(
                                                text = if (img.fromZip) "ZIP ${index + 1}/${detail.images.size}" else "${index + 1}/${detail.images.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Linen,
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

@Composable
private fun AttachedVideoCard(
    video: MediaVideoItem,
    onPlay: () -> Unit,
    onCopy: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    Surface(
        color = LinenCard,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = Terracotta, shape = RoundedCornerShape(50)) {
                    Text(
                        video.extension.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Linen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Text(
                    video.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextOnLinen,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(containerColor = Terracotta, contentColor = Linen),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reproducir en streaming", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar URL", tint = Charcoal)
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Externo", tint = Charcoal)
                }
            }
        }
    }
}

@Composable
private fun ExternalLinkCard(
    link: ExternalLinkItem,
    onPrimaryAction: () -> Unit,
    onOpenWeb: () -> Unit,
    onCopy: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    val badgeColor = when (link.hostType) {
        LinkHostType.MEDIAFIRE -> Terracotta
        LinkHostType.MEGA -> TerracottaDark
        LinkHostType.DIRECT_VIDEO, LinkHostType.CATBOX -> Terracotta
        else -> Charcoal
    }
    val actionLabel = when (link.hostType) {
        LinkHostType.MEDIAFIRE -> "Resolver y reproducir"
        LinkHostType.DIRECT_VIDEO, LinkHostType.CATBOX -> "Reproducir"
        LinkHostType.MEGA -> "Abrir en visor MEGA"
        else -> "Abrir en visor"
    }

    Surface(
        color = LinenCard,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = badgeColor, shape = RoundedCornerShape(50)) {
                    Text(
                        link.hostType.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Linen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Text(
                    link.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextOnLinen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                link.url,
                style = MaterialTheme.typography.bodySmall,
                color = TextMutedOnLinen,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPrimaryAction,
                    colors = ButtonDefaults.buttonColors(containerColor = badgeColor, contentColor = Linen),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        if (link.hostType.canTryExoPlayer) Icons.Filled.PlayArrow else Icons.Filled.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(actionLabel, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                if (link.hostType == LinkHostType.MEDIAFIRE) {
                    IconButton(onClick = onOpenWeb) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = "Visor Web", tint = Charcoal)
                    }
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar", tint = Charcoal)
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(Icons.Filled.Link, contentDescription = "Abrir fuera", tint = Charcoal)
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
                .background(Charcoal),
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
            color = TextMutedOnLinen,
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
                    .background(Charcoal.copy(alpha = 0.72f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${pagerState.currentPage + 1} / ${images.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = Linen,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = Linen)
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
