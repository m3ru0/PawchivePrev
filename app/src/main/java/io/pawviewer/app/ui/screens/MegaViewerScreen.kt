package io.pawviewer.app.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

private enum class MegaFilter(val label: String) {
    ALL("Todo"),
    VIDEOS("Videos"),
    IMAGES("Imágenes"),
    ARCHIVES("ZIP / Otros"),
}

private data class MegaDownloadProgress(
    val fileName: String,
    val bytesDone: Long,
    val bytesTotal: Long,
    val completedUri: Uri? = null,
    val canOpenUri: Boolean = false,
    val error: String? = null,
)

private sealed class MegaImageTarget {
    data class RemoteList(
        val images: List<MegaNode>,
        val startIndex: Int,
    ) : MegaImageTarget()

    data class LocalExtracted(
        val file: File,
        val displayName: String,
    ) : MegaImageTarget()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MegaViewerScreen(
    url: String,
    title: String,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var reloadNonce by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var loadResult by remember { mutableStateOf<MegaLoadResult?>(null) }

    val folderStack = remember { mutableStateListOf<String>() }
    var activeFilter by remember { mutableStateOf(MegaFilter.ALL) }

    var activeVideoNode by remember { mutableStateOf<MegaNode?>(null) }
    var activeImageTarget by remember { mutableStateOf<MegaImageTarget?>(null) }
    var activeZipNode by remember { mutableStateOf<MegaNode?>(null) }

    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var downloadState by remember { mutableStateOf<MegaDownloadProgress?>(null) }

    fun startDownload(node: MegaNode) {
        downloadJob?.cancel()
        downloadState = MegaDownloadProgress(fileName = node.name, bytesDone = 0L, bytesTotal = node.size)
        downloadJob = scope.launch {
            try {
                val saved = saveMegaNodeToDownloads(context, node) { done, total ->
                    downloadState = MegaDownloadProgress(
                        fileName = node.name,
                        bytesDone = done,
                        bytesTotal = total,
                    )
                }
                downloadState = MegaDownloadProgress(
                    fileName = node.name,
                    bytesDone = node.size.coerceAtLeast(1L),
                    bytesTotal = node.size.coerceAtLeast(1L),
                    completedUri = saved.first,
                    canOpenUri = saved.second,
                )
            } catch (_: CancellationException) {
                downloadState = null
            } catch (t: Throwable) {
                downloadState = MegaDownloadProgress(
                    fileName = node.name,
                    bytesDone = 0L,
                    bytesTotal = node.size,
                    error = t.message ?: "No se pudo descargar",
                )
            }
        }
    }

    LaunchedEffect(url, reloadNonce) {
        isLoading = true
        errorMessage = null
        loadResult = null
        folderStack.clear()
        val parsed = MegaCrypto.parseLink(url)
        if (parsed == null) {
            errorMessage = "Enlace de MEGA no reconocido."
            isLoading = false
            return@LaunchedEffect
        }
        try {
            val loaded = MegaClient.loadTarget(parsed)
            loadResult = loaded
            if (loaded is MegaLoadResult.Folder) {
                folderStack.add(loaded.initialFolderId)
            } else if (loaded is MegaLoadResult.SingleFile) {
                val n = loaded.node
                when {
                    MegaClient.isVideoName(n.name) -> activeVideoNode = n
                    MegaClient.isImageName(n.name) -> activeImageTarget = MegaImageTarget.RemoteList(listOf(n), 0)
                    MegaClient.isZipName(n.name) -> activeZipNode = n
                }
            }
        } catch (t: Throwable) {
            errorMessage = t.message ?: "Error al abrir el enlace de MEGA."
        } finally {
            isLoading = false
        }
    }

    val folderListing = (loadResult as? MegaLoadResult.Folder)?.listing
    val currentFolderId = folderStack.lastOrNull() ?: folderListing?.rootId
    val currentFolderNode = if (folderListing != null && currentFolderId != null) {
        folderListing.nodesById[currentFolderId]
    } else {
        null
    }

    BackHandler(enabled = folderStack.size > 1) {
        folderStack.removeAt(folderStack.lastIndex)
    }

    val topTitle = when (val res = loadResult) {
        is MegaLoadResult.Folder -> currentFolderNode?.name ?: res.listing.rootName
        is MegaLoadResult.SingleFile -> res.node.name
        null -> title.ifBlank { "MEGA" }
    }

    Scaffold(
        containerColor = PawColors.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            topTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (folderListing != null) "Carpeta MEGA nativa" else "Archivo MEGA nativo",
                            style = MaterialTheme.typography.labelSmall,
                            color = PawColors.textMuted,
                            maxLines = 1,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (folderStack.size > 1) {
                            folderStack.removeAt(folderStack.lastIndex)
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
                actions = {
                    IconButton(onClick = { reloadNonce++ }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Recargar")
                    }
                    IconButton(onClick = { onOpenInBrowser(url) }) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = "Abrir en navegador")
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
        bottomBar = {
            downloadState?.let { dl ->
                MegaDownloadBar(
                    state = dl,
                    onCancel = {
                        downloadJob?.cancel()
                        downloadState = null
                    },
                    onDismiss = { downloadState = null },
                    onOpen = { uri ->
                        val ext = dl.fileName.substringAfterLast('.', "").lowercase()
                        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, mime)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            Toast.makeText(context, "Guardado en Descargas/PawViewer", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = PawColors.accent)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Desencriptando índice de MEGA...",
                            color = PawColors.textMuted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                errorMessage != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            errorMessage.orEmpty(),
                            color = PawColors.textPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { reloadNonce++ },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.elevated,
                                    contentColor = PawColors.textPrimary,
                                ),
                            ) {
                                Text("Reintentar")
                            }
                            Button(
                                onClick = { onOpenInBrowser(url) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.accent,
                                    contentColor = PawColors.onAccent,
                                ),
                            ) {
                                Text("Abrir fuera")
                            }
                        }
                    }
                }

                loadResult is MegaLoadResult.SingleFile -> {
                    val fileNode = (loadResult as MegaLoadResult.SingleFile).node
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MegaNodeCard(
                            node = fileNode,
                            onOpen = {
                                when {
                                    MegaClient.isVideoName(fileNode.name) -> activeVideoNode = fileNode
                                    MegaClient.isImageName(fileNode.name) -> {
                                        activeImageTarget = MegaImageTarget.RemoteList(listOf(fileNode), 0)
                                    }
                                    MegaClient.isZipName(fileNode.name) -> activeZipNode = fileNode
                                    else -> startDownload(fileNode)
                                }
                            },
                            onDownload = { startDownload(fileNode) },
                        )
                    }
                }

                folderListing != null && currentFolderId != null -> {
                    val rawChildren = folderListing.childrenByParent[currentFolderId].orEmpty()
                    val filteredChildren = rawChildren.filter { node ->
                        if (node.isFolder) {
                            activeFilter == MegaFilter.ALL
                        } else {
                            when (activeFilter) {
                                MegaFilter.ALL -> true
                                MegaFilter.VIDEOS -> MegaClient.isVideoName(node.name)
                                MegaFilter.IMAGES -> MegaClient.isImageName(node.name)
                                MegaFilter.ARCHIVES -> !MegaClient.isVideoName(node.name) && !MegaClient.isImageName(node.name)
                            }
                        }
                    }
                    val folderImages = rawChildren.filter { !it.isFolder && MegaClient.isImageName(it.name) }

                    Column(modifier = Modifier.fillMaxSize()) {
                        MegaBreadcrumbBar(
                            listing = folderListing,
                            folderStack = folderStack,
                            onSelectDepth = { index ->
                                while (folderStack.size > index + 1) {
                                    folderStack.removeAt(folderStack.lastIndex)
                                }
                            },
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MegaFilter.entries.forEach { filter ->
                                val selected = activeFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { activeFilter = filter },
                                    label = { Text(filter.label, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PawColors.pillActive,
                                        selectedLabelColor = PawColors.onPillActive,
                                        containerColor = PawColors.card,
                                        labelColor = PawColors.textMuted,
                                    ),
                                )
                            }
                        }

                        if (filteredChildren.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "No hay elementos en esta categoría.",
                                    color = PawColors.textMuted,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(filteredChildren, key = { it.id }) { node ->
                                    MegaNodeCard(
                                        node = node,
                                        onOpen = {
                                            when {
                                                node.isFolder -> {
                                                    activeFilter = MegaFilter.ALL
                                                    folderStack.add(node.id)
                                                }
                                                MegaClient.isVideoName(node.name) -> activeVideoNode = node
                                                MegaClient.isImageName(node.name) -> {
                                                    val idx = folderImages.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                                                    activeImageTarget = MegaImageTarget.RemoteList(
                                                        images = if (folderImages.isEmpty()) listOf(node) else folderImages,
                                                        startIndex = idx,
                                                    )
                                                }
                                                MegaClient.isZipName(node.name) -> activeZipNode = node
                                                else -> startDownload(node)
                                            }
                                        },
                                        onDownload = { startDownload(node) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activeVideoNode?.let { videoNode ->
        MegaVideoDialog(
            node = videoNode,
            onDismiss = { activeVideoNode = null },
            onDownload = { startDownload(videoNode) },
            onOpenInBrowser = { onOpenInBrowser(url) },
        )
    }

    activeImageTarget?.let { target ->
        MegaImageViewerDialog(
            target = target,
            onDismiss = { activeImageTarget = null },
            onDownloadNode = { node -> startDownload(node) },
        )
    }

    activeZipNode?.let { zipNode ->
        MegaZipPreviewDialog(
            node = zipNode,
            onDismiss = { activeZipNode = null },
            onDownloadZip = { startDownload(zipNode) },
            onPreviewExtractedImage = { file, name ->
                activeImageTarget = MegaImageTarget.LocalExtracted(file, name)
            },
        )
    }
}

@Composable
private fun MegaBreadcrumbBar(
    listing: MegaFolderListing,
    folderStack: List<String>,
    onSelectDepth: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        folderStack.forEachIndexed { idx, folderId ->
            val label = listing.nodesById[folderId]?.name ?: listing.rootName
            val isLast = idx == folderStack.lastIndex
            Text(
                text = label,
                maxLines = 1,
                color = if (isLast) PawColors.textPrimary else PawColors.accent,
                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isLast) { onSelectDepth(idx) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
            if (!isLast) {
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = PawColors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun MegaNodeCard(
    node: MegaNode,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
) {
    val thumbBytes by produceState<ByteArray?>(
        initialValue = MegaClient.getCachedThumbnail(node.id),
        key1 = node.id,
    ) {
        if (!node.isFolder && value == null && (node.thumbHandle != null || node.previewHandle != null)) {
            value = MegaClient.fetchThumbnailBytes(node)
        }
    }
    val thumbBitmap = remember(thumbBytes) {
        thumbBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    val typeBadge = when {
        node.isFolder -> "CARPETA"
        MegaClient.isVideoName(node.name) -> "VIDEO"
        MegaClient.isImageName(node.name) -> "IMAGEN"
        MegaClient.isZipName(node.name) -> "ZIP"
        else -> node.extension.uppercase(Locale.ROOT).ifBlank { "ARCHIVO" }
    }

    val iconVector = when {
        node.isFolder -> Icons.Filled.Folder
        MegaClient.isVideoName(node.name) -> Icons.Filled.PlayCircle
        MegaClient.isImageName(node.name) -> Icons.Filled.Image
        MegaClient.isZipName(node.name) -> Icons.Filled.FolderZip
        else -> Icons.Filled.InsertDriveFile
    }

    Surface(
        color = PawColors.card,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, PawColors.stroke),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PawColors.elevated),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = node.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (MegaClient.isVideoName(node.name)) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.65f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = null,
                        tint = PawColors.accent,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    node.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = PawColors.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (node.isFolder) typeBadge else "$typeBadge  •  ${formatByteSize(node.size)}",
                    color = PawColors.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            if (!node.isFolder) {
                IconButton(onClick = onDownload) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = "Descargar",
                        tint = PawColors.accent,
                    )
                }
            } else {
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = PawColors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun MegaDownloadBar(
    state: MegaDownloadProgress,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onOpen: (Uri) -> Unit,
) {
    val progress = if (state.bytesTotal > 0L) {
        (state.bytesDone.toFloat() / state.bytesTotal.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        color = PawColors.elevated,
        border = BorderStroke(1.dp, PawColors.stroke),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        state.fileName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = PawColors.textPrimary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    val subtitle = when {
                        state.error != null -> state.error
                        state.completedUri != null -> "Guardado en Descargas/PawViewer"
                        else -> "${formatByteSize(state.bytesDone)} / ${formatByteSize(state.bytesTotal)}"
                    }
                    Text(
                        subtitle,
                        color = if (state.error != null) PawColors.accent else PawColors.textMuted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Spacer(Modifier.width(8.dp))
                when {
                    state.completedUri != null -> {
                        if (state.canOpenUri) {
                            TextButton(onClick = { onOpen(state.completedUri) }) {
                                Text("Abrir", color = PawColors.accent, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = PawColors.textMuted)
                        }
                    }
                    state.error != null -> {
                        TextButton(onClick = onDismiss) {
                            Text("Cerrar", color = PawColors.textMuted)
                        }
                    }
                    else -> {
                        TextButton(onClick = onCancel) {
                            Text("Cancelar", color = PawColors.accent)
                        }
                    }
                }
            }
            if (state.completedUri == null && state.error == null) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = PawColors.accent,
                    trackColor = PawColors.card,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun MegaVideoDialog(
    node: MegaNode,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onOpenInBrowser: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var retryNonce by remember { mutableIntStateOf(0) }
    var playerError by remember(retryNonce) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(node.id, retryNonce) {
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
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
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
                Text(
                    node.name,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDownload) {
                    Icon(Icons.Filled.Download, contentDescription = "Descargar", tint = Color.White)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (playerError != null) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            playerError.orEmpty(),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { retryNonce++ },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.elevated,
                                    contentColor = PawColors.textPrimary,
                                ),
                            ) {
                                Text("Reintentar")
                            }
                            Button(
                                onClick = onOpenInBrowser,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.accent,
                                    contentColor = PawColors.onAccent,
                                ),
                            ) {
                                Text("Abrir fuera")
                            }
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
        }
    }
}

@Composable
private fun MegaImageViewerDialog(
    target: MegaImageTarget,
    onDismiss: () -> Unit,
    onDownloadNode: (MegaNode) -> Unit,
) {
    val context = LocalContext.current
    var currentIndex by remember(target) {
        mutableIntStateOf(if (target is MegaImageTarget.RemoteList) target.startIndex else 0)
    }
    var localFile by remember { mutableStateOf<File?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var bytesDone by remember { mutableLongStateOf(0L) }
    var bytesTotal by remember { mutableLongStateOf(0L) }

    var scale by remember(currentIndex, target) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex, target) { mutableStateOf(Offset.Zero) }

    val activeRemoteNode = (target as? MegaImageTarget.RemoteList)?.images?.getOrNull(currentIndex)
    val displayName = when (target) {
        is MegaImageTarget.RemoteList -> activeRemoteNode?.name.orEmpty()
        is MegaImageTarget.LocalExtracted -> target.displayName
    }
    val totalCount = if (target is MegaImageTarget.RemoteList) target.images.size else 1

    LaunchedEffect(target, currentIndex) {
        loadError = null
        when (target) {
            is MegaImageTarget.LocalExtracted -> {
                localFile = target.file
                isLoading = false
            }
            is MegaImageTarget.RemoteList -> {
                val node = activeRemoteNode ?: return@LaunchedEffect
                isLoading = true
                bytesDone = 0L
                bytesTotal = node.size
                val cacheDir = File(context.cacheDir, "mega_previews").apply { mkdirs() }
                val ext = node.extension.ifBlank { "jpg" }
                val cached = File(cacheDir, "${node.id}.$ext")
                if (cached.exists() && cached.length() == node.size && node.size > 0L) {
                    localFile = cached
                    isLoading = false
                    return@LaunchedEffect
                }
                try {
                    MegaClient.downloadToFile(node, cached) { done, total ->
                        bytesDone = done
                        bytesTotal = total
                    }
                    localFile = cached
                } catch (t: Throwable) {
                    loadError = t.message ?: "No se pudo cargar la imagen"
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
                        displayName,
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
                if (activeRemoteNode != null) {
                    IconButton(onClick = { onDownloadNode(activeRemoteNode) }) {
                        Icon(Icons.Filled.Download, contentDescription = "Descargar", tint = Color.White)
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
                    isLoading -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = PawColors.accent)
                            if (bytesTotal > 0L) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "${formatByteSize(bytesDone)} / ${formatByteSize(bytesTotal)}",
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                    loadError != null -> {
                        Text(
                            loadError.orEmpty(),
                            color = Color.White,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                    localFile != null -> {
                        AsyncImage(
                            model = localFile,
                            contentDescription = displayName,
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

            if (target is MegaImageTarget.RemoteList && target.images.size > 1) {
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

@Composable
private fun MegaZipPreviewDialog(
    node: MegaNode,
    onDismiss: () -> Unit,
    onDownloadZip: () -> Unit,
    onPreviewExtractedImage: (File, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf(emptyList<MegaZipEntry>()) }
    var extractingName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(node.id) {
        isLoading = true
        errorMsg = null
        try {
            entries = MegaClient.listZipEntries(node)
        } catch (t: Throwable) {
            errorMsg = t.message ?: "No se pudo leer el índice del ZIP"
        } finally {
            isLoading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = PawColors.background,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PawColors.card)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = PawColors.textPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            node.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = PawColors.textPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Contenido del ZIP  •  ${formatByteSize(node.size)}",
                            color = PawColors.textMuted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    IconButton(onClick = onDownloadZip) {
                        Icon(Icons.Filled.Download, contentDescription = "Descargar ZIP", tint = PawColors.accent)
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator(color = PawColors.accent)
                                Spacer(Modifier.height(10.dp))
                                Text("Leyendo índice remoto del ZIP...", color = PawColors.textMuted)
                            }
                        }
                        errorMsg != null -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(errorMsg.orEmpty(), color = PawColors.textPrimary)
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = onDownloadZip,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PawColors.accent,
                                        contentColor = PawColors.onAccent,
                                    ),
                                ) {
                                    Text("Descargar ZIP completo")
                                }
                            }
                        }
                        entries.isEmpty() -> {
                            Text(
                                "El ZIP no contiene archivos.",
                                color = PawColors.textMuted,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        else -> {
                            LazyColumn(
                                contentPadding = PaddingValues(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(entries, key = { it.name }) { entry ->
                                    val isImg = MegaClient.isImageName(entry.name)
                                    Surface(
                                        color = PawColors.card,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, PawColors.stroke),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = isImg && extractingName == null) {
                                                extractingName = entry.name
                                                scope.launch {
                                                    try {
                                                        val safeName = entry.name.replace('/', '_')
                                                        val outDir = File(context.cacheDir, "mega_previews").apply { mkdirs() }
                                                        val outFile = File(outDir, "${node.id}_$safeName")
                                                        MegaClient.extractZipEntryToFile(node, entry, outFile)
                                                        onPreviewExtractedImage(outFile, entry.name)
                                                    } catch (t: Throwable) {
                                                        Toast.makeText(
                                                            context,
                                                            t.message ?: "No se pudo extraer la imagen",
                                                            Toast.LENGTH_LONG,
                                                        ).show()
                                                    } finally {
                                                        extractingName = null
                                                    }
                                                }
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = if (isImg) Icons.Filled.Image else Icons.Filled.InsertDriveFile,
                                                contentDescription = null,
                                                tint = if (isImg) PawColors.accent else PawColors.textMuted,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    entry.name,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = PawColors.textPrimary,
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                                Text(
                                                    formatByteSize(entry.uncompressedSize) +
                                                        if (isImg) "  •  Toca para previsualizar" else "  •  Descarga el ZIP para abrir",
                                                    color = PawColors.textMuted,
                                                    style = MaterialTheme.typography.labelSmall,
                                                )
                                            }
                                            if (extractingName == entry.name) {
                                                CircularProgressIndicator(
                                                    color = PawColors.accent,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(18.dp),
                                                )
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
    }
}

private suspend fun saveMegaNodeToDownloads(
    context: Context,
    node: MegaNode,
    onProgress: (Long, Long) -> Unit,
): Pair<Uri, Boolean> = withContext(Dispatchers.IO) {
    val safeName = node.name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "mega_${node.id}" }
    val ext = safeName.substringAfterLast('.', "").lowercase()
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/PawViewer")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("No se pudo crear el archivo en Descargas")
        try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("No se pudo abrir flujo de escritura")
            out.use { stream ->
                MegaClient.streamDecryptedToOutput(node, stream, onProgress)
            }
            val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, doneValues, null, null)
            uri to true
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    } else {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir, "PawViewer")
        dir.mkdirs()
        val dest = File(dir, safeName)
        MegaClient.downloadToFile(node, dest, onProgress)
        Uri.fromFile(dest) to false
    }
}

private fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIdx = 0
    while (value >= 1024.0 && unitIdx < units.lastIndex) {
        value /= 1024.0
        unitIdx++
    }
    return if (unitIdx == 0) {
        "$bytes B"
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unitIdx])
    }
}
