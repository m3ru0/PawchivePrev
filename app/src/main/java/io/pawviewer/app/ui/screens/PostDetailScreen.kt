@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package io.pawviewer.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import io.pawviewer.app.ui.theme.BorderInk
import io.pawviewer.app.ui.theme.CharcoalBg
import io.pawviewer.app.ui.theme.CharcoalElevated
import io.pawviewer.app.ui.theme.CharcoalSurface
import io.pawviewer.app.ui.theme.ForestGreen
import io.pawviewer.app.ui.theme.ForestGreenLight
import io.pawviewer.app.ui.theme.MediaFireBlue
import io.pawviewer.app.ui.theme.MegaBlue
import io.pawviewer.app.ui.theme.Terracotta
import io.pawviewer.app.ui.theme.TextPrimary
import io.pawviewer.app.ui.theme.TextSecondary
import io.pawviewer.app.ui.theme.WarmSand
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
    onBack: () -> Unit,
    onOpenCreator: (service: String, userId: String) -> Unit,
    onPlayVideo: (url: String, title: String, resolveMediaFire: Boolean) -> Unit,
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
        containerColor = CharcoalBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.detail?.summary?.title ?: "Post",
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
                    if (state.detail != null) {
                        IconButton(onClick = { readerHorizontal = !readerHorizontal }) {
                            Icon(
                                if (readerHorizontal) Icons.Filled.ViewStream else Icons.Filled.ViewCarousel,
                                contentDescription = "Cambiar modo lector",
                                tint = WarmSand,
                            )
                        }
                        IconButton(onClick = viewModel::toggleFavorite) {
                            Icon(
                                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorito",
                                tint = if (isFavorite) Terracotta else WarmSand,
                            )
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
            state.isLoading -> LoadingStateView("Cargando post…", modifier = Modifier.padding(padding))
            state.errorMessage != null -> ErrorStateView(state.errorMessage.orEmpty(), onRetry = viewModel::load, modifier = Modifier.padding(padding))
            state.detail != null -> {
                val detail = state.detail!!
                val summary = detail.summary
                val hasVideosOrLinks = detail.videos.isNotEmpty() || detail.externalLinks.isNotEmpty()

                LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize().padding(padding),
                ) {
                    // Header info & prominent Favorite button
                    item {
                        Surface(
                            color = CharcoalSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, BorderInk),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ServiceBadge(summary.serviceLabel)
                                    val dateText = formatEpochDate(summary.dateMs)
                                    if (dateText.isNotEmpty()) {
                                        Text(dateText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                                Text(summary.title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)

                                // Creator button
                                Surface(
                                    color = CharcoalElevated,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, BorderInk),
                                    modifier = Modifier.clickable { onOpenCreator(summary.service, summary.userId) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Filled.Person, contentDescription = null, tint = WarmSand, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = summary.creatorName ?: "Ver creador #${summary.userId}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = WarmSand,
                                        )
                                    }
                                }

                                // Media summary pills
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (detail.images.isNotEmpty()) MediaPill(Icons.Filled.Image, "${detail.images.size} imágenes")
                                    if (detail.videos.isNotEmpty()) MediaPill(Icons.Filled.PlayArrow, "${detail.videos.size} videos", Terracotta, WarmSand)
                                    if (detail.externalLinks.isNotEmpty()) MediaPill(Icons.Filled.Link, "${detail.externalLinks.size} enlaces", ForestGreen, WarmSand)
                                    if (detail.zipCount > 0) MediaPill(Icons.Filled.FolderZip, "${detail.zipCount} zip")
                                }

                                // Primary actions: Favorite (no download clutter!) + Web fallback
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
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
                                    Surface(
                                        color = CharcoalElevated,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, BorderInk),
                                        modifier = Modifier.clickable {
                                            val postUrl = "${settings.normalizedBaseUrl}/${summary.service}/user/${summary.userId}/post/${summary.postId}"
                                            onOpenWeb(postUrl, summary.title)
                                        },
                                    ) {
                                        Box(modifier = Modifier.padding(10.dp)) {
                                            Icon(Icons.Filled.OpenInBrowser, contentDescription = "Abrir en web", tint = TextPrimary)
                                        }
                                    }
                                }

                                if (summary.tags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        summary.tags.take(15).forEach { tag ->
                                            Surface(color = CharcoalElevated, shape = RoundedCornerShape(6.dp)) {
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

                                if (detail.contentPlainText.isNotBlank()) {
                                    Surface(
                                        color = CharcoalBg,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, BorderInk),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = detail.contentPlainText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Quick section tabs so user can jump directly to videos/links
                    if (hasVideosOrLinks || detail.images.isNotEmpty()) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PostSectionTab.entries.forEach { tab ->
                                    FilterChip(
                                        selected = activeTab == tab,
                                        onClick = { activeTab = tab },
                                        label = { Text(tab.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = if (tab == PostSectionTab.MEDIA_LINKS) Terracotta else ForestGreenLight,
                                            selectedLabelColor = WarmSand,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    // Videos & External Links section
                    if (activeTab == PostSectionTab.ALL || activeTab == PostSectionTab.MEDIA_LINKS) {
                        if (detail.videos.isNotEmpty()) {
                            item {
                                Text("Videos adjuntos", style = MaterialTheme.typography.titleMedium, color = WarmSand)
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
                                Text("Enlaces externos (MediaFire, MEGA y más)", style = MaterialTheme.typography.titleMedium, color = WarmSand)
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

                    // ZIP hint when ZIP images setting is disabled
                    if (detail.zipCount > 0 && !detail.zipImagesLoaded && activeTab != PostSectionTab.MEDIA_LINKS) {
                        item {
                            Surface(
                                color = CharcoalElevated,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, BorderInk),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    "Este post incluye ${detail.zipCount} archivo(s) .zip. Activa \"Leer imágenes dentro de .zip\" en Ajustes para verlas en streaming por rangos HTTP.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarmSand,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }

                    // Images section
                    if (activeTab == PostSectionTab.ALL || activeTab == PostSectionTab.IMAGES) {
                        if (detail.images.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Galería (${detail.images.size})", style = MaterialTheme.typography.titleMedium, color = WarmSand)
                                    Text(
                                        if (readerHorizontal) "Horizontal" else "Vertical",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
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
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(CharcoalSurface)
                                            .clickable { zoomStartIndex = index },
                                    ) {
                                        AsyncImage(
                                            model = img.url,
                                            contentDescription = img.name ?: "Imagen ${index + 1}",
                                            contentScale = ContentScale.FillWidth,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Surface(
                                            color = Color(0xAA121212),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(8.dp),
                                        ) {
                                            Text(
                                                text = if (img.fromZip) "ZIP ${index + 1}/${detail.images.size}" else "${index + 1}/${detail.images.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = WarmSand,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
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

                // Fullscreen zoomable viewer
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
        color = CharcoalSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, BorderInk),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = Terracotta, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        video.extension.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmSand,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
                Text(
                    video.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(containerColor = Terracotta, contentColor = WarmSand),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reproducir en streaming", fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar URL", tint = TextSecondary)
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Externo", tint = TextSecondary)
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
        LinkHostType.MEDIAFIRE -> MediaFireBlue
        LinkHostType.MEGA -> MegaBlue
        LinkHostType.DIRECT_VIDEO, LinkHostType.CATBOX -> Terracotta
        else -> ForestGreen
    }
    val actionLabel = when (link.hostType) {
        LinkHostType.MEDIAFIRE -> "Resolver y reproducir"
        LinkHostType.DIRECT_VIDEO, LinkHostType.CATBOX -> "Reproducir"
        LinkHostType.MEGA -> "Abrir en visor MEGA"
        else -> "Abrir en visor"
    }

    Surface(
        color = CharcoalSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, BorderInk),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = badgeColor, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        link.hostType.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
                Text(
                    link.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                link.url,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPrimaryAction,
                    colors = ButtonDefaults.buttonColors(containerColor = badgeColor, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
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
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = "Visor Web", tint = WarmSand)
                    }
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar", tint = TextSecondary)
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(Icons.Filled.Link, contentDescription = "Abrir fuera", tint = TextSecondary)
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
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black),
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
            color = TextSecondary,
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
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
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
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${pagerState.currentPage + 1} / ${images.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = WarmSand,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = Color.White)
                }
            }
        }
    }
}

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
