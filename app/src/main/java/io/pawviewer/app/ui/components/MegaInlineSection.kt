package io.pawviewer.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.pawviewer.app.data.network.MegaClient
import io.pawviewer.app.data.network.MegaCrypto
import io.pawviewer.app.data.network.MegaDecryptDataSource
import io.pawviewer.app.data.network.MegaFolderListing
import io.pawviewer.app.data.network.MegaLoadResult
import io.pawviewer.app.data.network.MegaNode
import io.pawviewer.app.data.network.MegaZipEntry
import io.pawviewer.app.ui.theme.PawColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private object MegaInlineCache {
    val resultCache = ConcurrentHashMap<String, MegaLoadResult>()
    private val downloadSemaphore = Semaphore(2)

    fun previewDir(context: Context): File =
        File(context.cacheDir, "mega_previews").apply { mkdirs() }

    fun cachedFileFor(context: Context, node: MegaNode): File {
        val ext = node.extension.ifBlank { "jpg" }
        return File(previewDir(context), "${node.id}.$ext")
    }

    suspend fun getOrFetchImage(
        context: Context,
        node: MegaNode,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        val target = cachedFileFor(context, node)
        if (target.exists() && target.length() > 0L && (node.size <= 0L || target.length() == node.size)) {
            return@withContext target
        }
        downloadSemaphore.withPermit {
            if (target.exists() && target.length() > 0L && (node.size <= 0L || target.length() == node.size)) {
                return@withPermit target
            }
            val temp = File(previewDir(context), "${node.id}.part")
            var lastReported = -1L
            try {
                MegaClient.downloadToFile(node, temp) { done, total ->
                    if (done == total || done - lastReported >= 131_072L) {
                        lastReported = done
                        onProgress(done, total)
                    }
                }
                if (target.exists()) target.delete()
                if (temp.renameTo(target)) target else temp
            } catch (e: CancellationException) {
                temp.delete()
                throw e
            } catch (t: Throwable) {
                temp.delete()
                throw t
            }
        }
    }
}

private sealed class MegaInlineImageViewerTarget {
    data class RemoteList(
        val images: List<MegaNode>,
        val startIndex: Int,
    ) : MegaInlineImageViewerTarget()

    data class ExtractedFile(
        val file: File,
        val name: String,
    ) : MegaInlineImageViewerTarget()
}

private const val INITIAL_INLINE_IMAGES = 10

@Composable
fun MegaInlineSection(
    url: String,
    onOpenFullViewer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val parsed = remember(url) { MegaCrypto.parseLink(url) } ?: return
    val context = LocalContext.current

    var reloadNonce by remember(url) { mutableIntStateOf(0) }
    var isLoading by remember(url, reloadNonce) { mutableStateOf(!MegaInlineCache.resultCache.containsKey(url)) }
    var errorMsg by remember(url, reloadNonce) { mutableStateOf<String?>(null) }
    var loadResult by remember(url, reloadNonce) { mutableStateOf(MegaInlineCache.resultCache[url]) }

    var activeFolderId by remember(url) { mutableStateOf<String?>(null) }
    var gridMode by remember(url) { mutableStateOf(false) }
    var visibleImageCount by remember(activeFolderId, reloadNonce) { mutableIntStateOf(INITIAL_INLINE_IMAGES) }
    var playingVideoId by remember(activeFolderId, reloadNonce) { mutableStateOf<String?>(null) }
    var viewerTarget by remember { mutableStateOf<MegaInlineImageViewerTarget?>(null) }

    LaunchedEffect(url, reloadNonce) {
        errorMsg = null
        val cached = MegaInlineCache.resultCache[url]
        if (cached != null) {
            loadResult = cached
            if (activeFolderId == null && cached is MegaLoadResult.Folder) {
                activeFolderId = cached.initialFolderId
            }
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        try {
            val loaded = MegaClient.loadTarget(parsed)
            MegaInlineCache.resultCache[url] = loaded
            loadResult = loaded
            if (loaded is MegaLoadResult.Folder) {
                activeFolderId = loaded.initialFolderId
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            errorMsg = t.message ?: "No se pudo leer el contenido de MEGA"
        } finally {
            isLoading = false
        }
    }

    Surface(
        color = PawColors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, PawColors.stroke),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                isLoading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        CircularProgressIndicator(
                            color = PawColors.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            "Cargando vista previa de MEGA aquí mismo...",
                            color = PawColors.textMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                errorMsg != null -> {
                    Text(
                        errorMsg.orEmpty(),
                        color = PawColors.textPrimary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                MegaInlineCache.resultCache.remove(url)
                                reloadNonce++
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reintentar")
                        }
                        TextButton(onClick = onOpenFullViewer) {
                            Text("Abrir en Visor MEGA", color = PawColors.accent)
                        }
                    }
                }

                loadResult is MegaLoadResult.SingleFile -> {
                    val fileNode = (loadResult as MegaLoadResult.SingleFile).node
                    when {
                        MegaClient.isImageName(fileNode.name) -> {
                            MegaInlineImageItem(
                                node = fileNode,
                                compact = false,
                                onClick = {
                                    viewerTarget = MegaInlineImageViewerTarget.RemoteList(listOf(fileNode), 0)
                                },
                            )
                        }
                        MegaClient.isVideoName(fileNode.name) -> {
                            MegaInlineVideoCard(
                                node = fileNode,
                                isPlaying = playingVideoId == fileNode.id,
                                onTogglePlay = {
                                    playingVideoId = if (playingVideoId == fileNode.id) null else fileNode.id
                                },
                                onOpenFullViewer = onOpenFullViewer,
                            )
                        }
                        MegaClient.isZipName(fileNode.name) -> {
                            MegaInlineZipCard(
                                node = fileNode,
                                onPreviewExtracted = { file, name ->
                                    viewerTarget = MegaInlineImageViewerTarget.ExtractedFile(file, name)
                                },
                                onOpenFullViewer = onOpenFullViewer,
                            )
                        }
                        else -> {
                            MegaInlineOtherFileRow(node = fileNode, onOpenFullViewer = onOpenFullViewer)
                        }
                    }
                }

                loadResult is MegaLoadResult.Folder -> {
                    val listing = (loadResult as MegaLoadResult.Folder).listing
                    val currentId = activeFolderId?.takeIf { it in listing.nodesById } ?: listing.rootId
                    val children = listing.childrenByParent[currentId].orEmpty()

                    val subfolders = children.filter { it.isFolder }
                    val videos = children.filter { !it.isFolder && MegaClient.isVideoName(it.name) }
                    val images = children.filter { !it.isFolder && MegaClient.isImageName(it.name) }
                    val zips = children.filter { !it.isFolder && MegaClient.isZipName(it.name) }
                    val others = children.filter {
                        !it.isFolder &&
                            !MegaClient.isVideoName(it.name) &&
                            !MegaClient.isImageName(it.name) &&
                            !MegaClient.isZipName(it.name)
                    }

                    val breadcrumbs = remember(listing, currentId) {
                        buildBreadcrumbs(listing, currentId)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                listing.nodesById[currentId]?.name ?: listing.rootName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = PawColors.textPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                buildSummaryLabel(images.size, videos.size, subfolders.size, zips.size + others.size),
                                color = PawColors.textMuted,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        TextButton(
                            onClick = onOpenFullViewer,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                Icons.Filled.OpenInBrowser,
                                contentDescription = null,
                                tint = PawColors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Todo", color = PawColors.accent, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (breadcrumbs.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            breadcrumbs.forEachIndexed { idx, crumb ->
                                val isLast = idx == breadcrumbs.lastIndex
                                Text(
                                    text = crumb.name,
                                    color = if (isLast) PawColors.textPrimary else PawColors.accent,
                                    fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = !isLast) { activeFolderId = crumb.id }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                                if (!isLast) {
                                    Icon(
                                        Icons.Filled.ChevronRight,
                                        contentDescription = null,
                                        tint = PawColors.textMuted,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (subfolders.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            subfolders.forEach { folder ->
                                FilterChip(
                                    selected = false,
                                    onClick = { activeFolderId = folder.id },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Folder,
                                            contentDescription = null,
                                            tint = PawColors.accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = {
                                        Text(
                                            folder.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PawColors.card,
                                        labelColor = PawColors.textPrimary,
                                    ),
                                )
                            }
                        }
                    }

                    videos.forEach { videoNode ->
                        MegaInlineVideoCard(
                            node = videoNode,
                            isPlaying = playingVideoId == videoNode.id,
                            onTogglePlay = {
                                playingVideoId = if (playingVideoId == videoNode.id) null else videoNode.id
                            },
                            onOpenFullViewer = onOpenFullViewer,
                        )
                    }

                    if (images.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "IMÁGENES (${images.size})",
                                color = PawColors.accent,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            TextButton(
                                onClick = { gridMode = !gridMode },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    if (gridMode) "Ver vertical" else "Ver cuadrícula",
                                    color = PawColors.textMuted,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }

                        val shownImages = images.take(visibleImageCount)
                        if (gridMode) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                shownImages.chunked(2).forEachIndexed { rowIdx, pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        pair.forEachIndexed { colIdx, node ->
                                            val globalIdx = rowIdx * 2 + colIdx
                                            Box(modifier = Modifier.weight(1f)) {
                                                MegaInlineImageItem(
                                                    node = node,
                                                    compact = true,
                                                    onClick = {
                                                        viewerTarget = MegaInlineImageViewerTarget.RemoteList(
                                                            images = images,
                                                            startIndex = globalIdx,
                                                        )
                                                    },
                                                )
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                shownImages.forEachIndexed { idx, node ->
                                    MegaInlineImageItem(
                                        node = node,
                                        compact = false,
                                        onClick = {
                                            viewerTarget = MegaInlineImageViewerTarget.RemoteList(
                                                images = images,
                                                startIndex = idx,
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        val remaining = images.size - shownImages.size
                        if (remaining > 0) {
                            OutlinedButton(
                                onClick = { visibleImageCount += INITIAL_INLINE_IMAGES },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                val nextBatch = minOf(remaining, INITIAL_INLINE_IMAGES)
                                Text(
                                    if (remaining > INITIAL_INLINE_IMAGES) {
                                        "Cargar $nextBatch más (faltan $remaining)"
                                    } else {
                                        "Cargar las $remaining restantes"
                                    },
                                    color = PawColors.textPrimary,
                                )
                            }
                        }
                    }

                    zips.forEach { zipNode ->
                        MegaInlineZipCard(
                            node = zipNode,
                            onPreviewExtracted = { file, name ->
                                viewerTarget = MegaInlineImageViewerTarget.ExtractedFile(file, name)
                            },
                            onOpenFullViewer = onOpenFullViewer,
                        )
                    }

                    others.forEach { otherNode ->
                        MegaInlineOtherFileRow(node = otherNode, onOpenFullViewer = onOpenFullViewer)
                    }

                    if (children.isEmpty()) {
                        Text(
                            "Esta carpeta está vacía.",
                            color = PawColors.textMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }

    viewerTarget?.let { target ->
        MegaInlineFullscreenImageDialog(
            target = target,
            onDismiss = { viewerTarget = null },
        )
    }
}

@Composable
private fun MegaInlineImageItem(
    node: MegaNode,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var localFile by remember(node.id) {
        val f = MegaInlineCache.cachedFileFor(context, node)
        mutableStateOf(
            if (f.exists() && f.length() > 0L && (node.size <= 0L || f.length() == node.size)) f else null
        )
    }
    var bytesDone by remember(node.id) { mutableLongStateOf(0L) }
    var bytesTotal by remember(node.id) { mutableLongStateOf(node.size) }
    var errorMsg by remember(node.id) { mutableStateOf<String?>(null) }
    var retryNonce by remember(node.id) { mutableIntStateOf(0) }

    LaunchedEffect(node.id, retryNonce) {
        if (localFile != null) return@LaunchedEffect
        errorMsg = null
        try {
            val file = MegaInlineCache.getOrFetchImage(context, node) { done, total ->
                bytesDone = done
                bytesTotal = total
            }
            localFile = file
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            errorMsg = t.message ?: "Error al cargar imagen"
        }
    }

    val boxModifier = if (compact) {
        Modifier
            .fillMaxWidth()
            .aspectRatio(0.8f)
            .clip(RoundedCornerShape(12.dp))
            .background(PawColors.card)
    } else {
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PawColors.card)
    }

    when {
        localFile != null -> {
            AsyncImage(
                model = localFile,
                contentDescription = node.name,
                contentScale = if (compact) ContentScale.Crop else ContentScale.FillWidth,
                modifier = boxModifier.clickable(onClick = onClick),
            )
        }
        errorMsg != null -> {
            Box(
                modifier = boxModifier
                    .height(if (compact) 140.dp else 96.dp)
                    .clickable { retryNonce++ }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        errorMsg.orEmpty(),
                        color = PawColors.textMuted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Toca para reintentar",
                        color = PawColors.accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        else -> {
            Box(
                modifier = boxModifier.height(if (compact) 140.dp else 170.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = PawColors.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp),
                    )
                    if (bytesTotal > 0L && bytesDone > 0L) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${formatMegaSize(bytesDone)} / ${formatMegaSize(bytesTotal)}",
                            color = PawColors.textMuted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    } else {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            node.name,
                            color = PawColors.textMuted,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun MegaInlineVideoCard(
    node: MegaNode,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onOpenFullViewer: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val thumbBytes by produceState<ByteArray?>(
        initialValue = MegaClient.getCachedThumbnail(node.id),
        key1 = node.id,
    ) {
        if (value == null && (node.thumbHandle != null || node.previewHandle != null)) {
            value = MegaClient.fetchThumbnailBytes(node)
        }
    }
    val thumbBitmap = remember(thumbBytes) {
        thumbBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    Surface(
        color = PawColors.card,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, PawColors.stroke),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.PlayCircle,
                    contentDescription = null,
                    tint = PawColors.accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        node.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = PawColors.textPrimary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        "VIDEO MEGA  •  ${formatMegaSize(node.size)}",
                        color = PawColors.textMuted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                TextButton(onClick = onTogglePlay) {
                    Text(if (isPlaying) "Cerrar" else "Reproducir", color = PawColors.accent)
                }
            }

            if (isPlaying) {
                var playerError by remember(node.id) { mutableStateOf<String?>(null) }
                val exoPlayer = remember(node.id) {
                    val factory = MegaDecryptDataSource.Factory(node)
                    val mediaUri = Uri.parse("https://mega.local/${Uri.encode(node.name)}")
                    ExoPlayer.Builder(context)
                        .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
                        .build()
                        .apply {
                            setMediaItem(MediaItem.fromUri(mediaUri))
                            playWhenReady = true
                            prepare()
                        }
                }

                DisposableEffect(exoPlayer) {
                    val listener = object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            playerError = error.cause?.message ?: "No se pudo reproducir (${error.errorCodeName})"
                        }
                    }
                    exoPlayer.addListener(listener)
                    onDispose {
                        exoPlayer.removeListener(listener)
                        exoPlayer.release()
                    }
                }

                DisposableEffect(lifecycleOwner, exoPlayer) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                            exoPlayer.pause()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    if (playerError != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text(playerError.orEmpty(), color = Color.White, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = onOpenFullViewer) {
                                Text("Abrir en Visor MEGA", color = PawColors.accent)
                            }
                        }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = true
                                    player = exoPlayer
                                }
                            },
                            update = { view ->
                                if (view.player !== exoPlayer) view.player = exoPlayer
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .background(PawColors.elevated)
                        .clickable(onClick = onTogglePlay),
                    contentAlignment = Alignment.Center,
                ) {
                    if (thumbBitmap != null) {
                        Image(
                            bitmap = thumbBitmap,
                            contentDescription = node.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Reproducir",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MegaInlineZipCard(
    node: MegaNode,
    onPreviewExtracted: (File, String) -> Unit,
    onOpenFullViewer: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by remember(node.id) { mutableStateOf(false) }
    var isLoading by remember(node.id) { mutableStateOf(false) }
    var errorMsg by remember(node.id) { mutableStateOf<String?>(null) }
    var entries by remember(node.id) { mutableStateOf<List<MegaZipEntry>?>(null) }
    var extractingName by remember(node.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(expanded, node.id) {
        if (!expanded || entries != null) return@LaunchedEffect
        isLoading = true
        errorMsg = null
        try {
            entries = MegaClient.listZipEntries(node)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            errorMsg = t.message ?: "No se pudo leer el índice del ZIP"
        } finally {
            isLoading = false
        }
    }

    Surface(
        color = PawColors.card,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PawColors.stroke),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.FolderZip,
                    contentDescription = null,
                    tint = PawColors.accent,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        node.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = PawColors.textPrimary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "ZIP  •  ${formatMegaSize(node.size)}  •  ${if (expanded) "Ocultar" else "Ver contenido"}",
                        color = PawColors.textMuted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when {
                        isLoading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = PawColors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    "Leyendo índice remoto del ZIP...",
                                    color = PawColors.textMuted,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        errorMsg != null -> {
                            Text(errorMsg.orEmpty(), color = PawColors.textMuted, style = MaterialTheme.typography.labelSmall)
                            TextButton(onClick = onOpenFullViewer) {
                                Text("Abrir en Visor MEGA para descargar", color = PawColors.accent)
                            }
                        }
                        entries.isNullOrEmpty() -> {
                            Text("ZIP vacío.", color = PawColors.textMuted, style = MaterialTheme.typography.labelSmall)
                        }
                        else -> {
                            entries.orEmpty().take(15).forEach { entry ->
                                val isImg = MegaClient.isImageName(entry.name)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(PawColors.elevated)
                                        .clickable(enabled = isImg && extractingName == null) {
                                            extractingName = entry.name
                                            scope.launch {
                                                try {
                                                    val safe = entry.name.replace('/', '_')
                                                    val outFile = File(MegaInlineCache.previewDir(context), "${node.id}_$safe")
                                                    MegaClient.extractZipEntryToFile(node, entry, outFile)
                                                    onPreviewExtracted(outFile, entry.name)
                                                } catch (t: Throwable) {
                                                    Toast.makeText(
                                                        context,
                                                        t.message ?: "No se pudo abrir la imagen del ZIP",
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                } finally {
                                                    extractingName = null
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = if (isImg) Icons.Filled.Image else Icons.Filled.InsertDriveFile,
                                        contentDescription = null,
                                        tint = if (isImg) PawColors.accent else PawColors.textMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        entry.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = PawColors.textPrimary,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (extractingName == entry.name) {
                                        CircularProgressIndicator(
                                            color = PawColors.accent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                            val totalZipEntries = entries?.size ?: 0
                            if (totalZipEntries > 15) {
                                TextButton(onClick = onOpenFullViewer) {
                                    Text("Ver los $totalZipEntries archivos en Visor MEGA", color = PawColors.accent)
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
private fun MegaInlineOtherFileRow(
    node: MegaNode,
    onOpenFullViewer: () -> Unit,
) {
    Surface(
        color = PawColors.card,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PawColors.stroke),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenFullViewer),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.InsertDriveFile, contentDescription = null, tint = PawColors.accent)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    node.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = PawColors.textPrimary,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    formatMegaSize(node.size),
                    color = PawColors.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = PawColors.textMuted)
        }
    }
}

@Composable
private fun MegaInlineFullscreenImageDialog(
    target: MegaInlineImageViewerTarget,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var currentIndex by remember(target) {
        mutableIntStateOf(if (target is MegaInlineImageViewerTarget.RemoteList) target.startIndex else 0)
    }
    var localFile by remember { mutableStateOf<File?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var scale by remember(currentIndex, target) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex, target) { mutableStateOf(Offset.Zero) }

    val activeNode = (target as? MegaInlineImageViewerTarget.RemoteList)?.images?.getOrNull(currentIndex)
    val totalCount = if (target is MegaInlineImageViewerTarget.RemoteList) target.images.size else 1
    val title = when (target) {
        is MegaInlineImageViewerTarget.RemoteList -> activeNode?.name.orEmpty()
        is MegaInlineImageViewerTarget.ExtractedFile -> target.name
    }

    LaunchedEffect(target, currentIndex) {
        errorMsg = null
        when (target) {
            is MegaInlineImageViewerTarget.ExtractedFile -> {
                localFile = target.file
                isLoading = false
            }
            is MegaInlineImageViewerTarget.RemoteList -> {
                val node = activeNode ?: return@LaunchedEffect
                isLoading = true
                try {
                    localFile = MegaInlineCache.getOrFetchImage(context, node)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    errorMsg = t.message ?: "Error al cargar imagen"
                } finally {
                    isLoading = false
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (totalCount > 1) {
                        Text(
                            "${currentIndex + 1} / $totalCount",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(currentIndex, target) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            offset = if (newScale > 1.05f) offset + pan else Offset.Zero
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isLoading -> CircularProgressIndicator(color = PawColors.accent)
                    errorMsg != null -> Text(errorMsg.orEmpty(), color = Color.White, modifier = Modifier.padding(24.dp))
                    localFile != null -> {
                        AsyncImage(
                            model = localFile,
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                },
                        )
                    }
                }
            }

            if (target is MegaInlineImageViewerTarget.RemoteList && target.images.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OutlinedButton(
                        enabled = currentIndex > 0,
                        onClick = { currentIndex-- },
                    ) {
                        Text("Anterior", color = if (currentIndex > 0) Color.White else Color.Gray)
                    }
                    OutlinedButton(
                        enabled = currentIndex < target.images.lastIndex,
                        onClick = { currentIndex++ },
                    ) {
                        Text("Siguiente", color = if (currentIndex < target.images.lastIndex) Color.White else Color.Gray)
                    }
                }
            }
        }
    }
}

private fun buildBreadcrumbs(listing: MegaFolderListing, currentId: String): List<MegaNode> {
    val chain = mutableListOf<MegaNode>()
    var cursor: String? = currentId
    val visited = mutableSetOf<String>()
    while (cursor != null && visited.add(cursor)) {
        val node = listing.nodesById[cursor] ?: break
        chain.add(node)
        if (node.id == listing.rootId) break
        cursor = node.parentId.takeIf { it.isNotBlank() && it in listing.nodesById }
    }
    return chain.reversed()
}

private fun buildSummaryLabel(images: Int, videos: Int, folders: Int, others: Int): String {
    val parts = mutableListOf<String>()
    if (images > 0) parts.add("$images imágenes")
    if (videos > 0) parts.add("$videos videos")
    if (folders > 0) parts.add("$folders carpetas")
    if (others > 0) parts.add("$others archivos")
    return if (parts.isEmpty()) "Carpeta vacía" else parts.joinToString("  •  ")
}

private fun formatMegaSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIdx = 0
    while (value >= 1024.0 && unitIdx < units.lastIndex) {
        value /= 1024.0
        unitIdx++
    }
    return if (unitIdx == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", value, units[unitIdx])
}
