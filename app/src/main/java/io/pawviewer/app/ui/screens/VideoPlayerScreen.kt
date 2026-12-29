package io.pawviewer.app.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import io.pawviewer.app.data.model.LinkHostType
import io.pawviewer.app.data.model.PostVideoCandidate
import io.pawviewer.app.data.model.VideoSourceKind
import io.pawviewer.app.data.network.ExternalVideoResolver
import io.pawviewer.app.data.network.MediaFireResolver
import io.pawviewer.app.data.network.MediaResolveResult
import io.pawviewer.app.data.network.PawchiveClient
import io.pawviewer.app.ui.theme.PawColors
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private val externalStreamClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

private fun buildMediaItem(url: String): MediaItem {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    val builder = MediaItem.Builder().setUri(url)
    if (path.endsWith(".m3u8")) {
        builder.setMimeType(MimeTypes.APPLICATION_M3U8)
    }
    return builder.build()
}

private fun buildRequestHeaders(
    hostType: LinkHostType,
    isNative: Boolean,
    explicitHeaders: Map<String, String>,
): Pair<String, Map<String, String>> {
    if (isNative) {
        val ua = explicitHeaders.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value ?: PawchiveClient.MOBILE_USER_AGENT
        val rest = explicitHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        return ua to rest
    }

    val ua = explicitHeaders.entries
        .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
        ?.value ?: MediaFireResolver.DESKTOP_USER_AGENT

    val defaultReferer = when (hostType) {
        LinkHostType.MEDIAFIRE -> "https://www.mediafire.com/"
        LinkHostType.DRIVE -> "https://drive.google.com/"
        LinkHostType.PIXELDRAIN -> "https://pixeldrain.com/"
        else -> null
    }

    val filtered = explicitHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
    val finalHeaders = if (defaultReferer != null && filtered.keys.none { it.equals("Referer", ignoreCase = true) }) {
        filtered + ("Referer" to defaultReferer)
    } else {
        filtered
    }
    return ua to finalHeaders
}

@OptIn(UnstableApi::class)
@Composable
fun InlinePostVideoPlayer(
    candidate: PostVideoCandidate,
    hasMultipleReady: Boolean,
    autoPlay: Boolean,
    okHttpClient: OkHttpClient,
    onPlaybackError: (candidateId: String, reason: String?) -> Unit,
    onPrevVideo: () -> Unit,
    onNextVideo: () -> Unit,
    onOpenWeb: (url: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val streamUrl = candidate.resolvedUrl ?: return
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnError by rememberUpdatedState(onPlaybackError)

    var isBuffering by remember(candidate.id, streamUrl) { mutableStateOf(true) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }

    val exoPlayer = remember(candidate.id, streamUrl) {
        val isNative = candidate.kind == VideoSourceKind.NATIVE_VIDEO
        val client = if (isNative) {
            okHttpClient.newBuilder()
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        } else {
            externalStreamClient
        }
        val (userAgent, extraHeaders) = buildRequestHeaders(
            hostType = candidate.hostType,
            isNative = isNative,
            explicitHeaders = candidate.headers,
        )
        val dataSourceFactory = OkHttpDataSource.Factory(client)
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
                setMediaItem(buildMediaItem(streamUrl))
                setPlaybackSpeed(playbackSpeed)
                playWhenReady = autoPlay
                prepare()
            }
    }

    DisposableEffect(exoPlayer, candidate.id) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                latestOnError(candidate.id, "Error de reproducción (${error.errorCodeName})")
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

    Surface(
        color = PawColors.card,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(PawColors.playerBg),
                contentAlignment = Alignment.Center,
            ) {
                if (!isFullscreen) {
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
                        update = { view ->
                            if (view.player !== exoPlayer) {
                                view.player = exoPlayer
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (isBuffering && !isFullscreen) {
                    CircularProgressIndicator(
                        color = PawColors.accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = candidate.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = PawColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = candidate.hostType.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = PawColors.accentText,
                        maxLines = 1,
                    )
                }

                if (hasMultipleReady) {
                    IconButton(onClick = onPrevVideo, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "Anterior",
                            tint = PawColors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onNextVideo, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = "Siguiente",
                            tint = PawColors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Box {
                    IconButton(onClick = { speedMenuOpen = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.Speed,
                            contentDescription = "Velocidad",
                            tint = PawColors.textPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = speedMenuOpen,
                        onDismissRequest = { speedMenuOpen = false },
                    ) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${speed}x" + if (playbackSpeed == speed) " ✓" else "") },
                                onClick = {
                                    playbackSpeed = speed
                                    exoPlayer.setPlaybackSpeed(speed)
                                    speedMenuOpen = false
                                },
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { onOpenWeb(candidate.originalUrl, candidate.label) },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.Filled.OpenInBrowser,
                        contentDescription = "Abrir en web",
                        tint = PawColors.textMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }

                IconButton(onClick = { isFullscreen = true }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Fullscreen,
                        contentDescription = "Pantalla completa",
                        tint = PawColors.accentText,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            BackHandler { isFullscreen = false }

            DisposableEffect(Unit) {
                val window = activity?.window
                if (activity != null && window != null) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                }
                onDispose {
                    if (activity != null && window != null) {
                        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        WindowCompat.getInsetsController(window, window.decorView)
                            .show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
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
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50)),
                ) {
                    Icon(
                        Icons.Filled.FullscreenExit,
                        contentDescription = "Salir de pantalla completa",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    sourceUrl: String,
    initialTitle: String,
    resolveMediaFire: Boolean,
    autoPlay: Boolean,
    okHttpClient: OkHttpClient,
    onBack: () -> Unit,
    onOpenInWebView: (url: String, title: String) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val inferredHost = remember(sourceUrl, resolveMediaFire) {
        if (resolveMediaFire) LinkHostType.MEDIAFIRE
        else ExternalVideoResolver.inferHostType(sourceUrl)
    }
    val shouldResolve = remember(sourceUrl, resolveMediaFire, inferredHost) {
        resolveMediaFire ||
            (inferredHost == LinkHostType.DRIVE && sourceUrl.contains("/file/d/", ignoreCase = true)) ||
            (inferredHost == LinkHostType.PIXELDRAIN && sourceUrl.contains("/u/", ignoreCase = true))
    }

    var isResolving by remember(sourceUrl, shouldResolve) { mutableStateOf(shouldResolve) }
    var resolvedStreamUrl by remember(sourceUrl, shouldResolve) {
        mutableStateOf(if (shouldResolve) null else sourceUrl)
    }
    var resolvedHeaders by remember(sourceUrl, shouldResolve) {
        mutableStateOf>(emptyMap())
    }
    var displayTitle by remember(sourceUrl, initialTitle) { mutableStateOf(initialTitle) }
    var fallbackMessage by remember(sourceUrl, shouldResolve) { mutableStateOf<String?>(null) }
    var playerError by remember(sourceUrl, shouldResolve) { mutableStateOf<String?>(null) }
    var webViewFallbackUrl by remember(sourceUrl, shouldResolve) { mutableStateOf<String?>(null) }
    var pendingFallbackReason by remember(sourceUrl, shouldResolve) { mutableStateOf<String?>(null) }
    var attemptCounter by remember(sourceUrl, shouldResolve) { mutableIntStateOf(0) }
    var isFullscreen by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var speedMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(sourceUrl, shouldResolve, attemptCounter) {
        fallbackMessage = null
        playerError = null
        webViewFallbackUrl = null
        pendingFallbackReason = null
        resolvedHeaders = emptyMap()

        if (!shouldResolve) {
            isResolving = false
            resolvedStreamUrl = sourceUrl
            return@LaunchedEffect
        }

        isResolving = true
        when (val res = ExternalVideoResolver.resolve(sourceUrl, inferredHost)) {
            is MediaResolveResult.DirectStream -> {
                displayTitle = res.title
                resolvedStreamUrl = res.streamUrl
                resolvedHeaders = res.headers
                webViewFallbackUrl = null
                isResolving = false
            }

            is MediaResolveResult.NotVideoFile -> {
                displayTitle = res.fileName
                fallbackMessage = res.reason
                resolvedStreamUrl = null
                webViewFallbackUrl = null
                isResolving = false
            }

            is MediaResolveResult.NeedsWebView -> {
                if (inferredHost == LinkHostType.MEDIAFIRE && !res.reason.contains("contraseña", ignoreCase = true)) {
                    pendingFallbackReason = res.reason
                    resolvedStreamUrl = null
                    webViewFallbackUrl = res.originalUrl
                    isResolving = true
                } else {
                    fallbackMessage = res.reason
                    resolvedStreamUrl = null
                    webViewFallbackUrl = null
                    isResolving = false
                }
            }
        }
    }

    val isExternalHost = inferredHost != LinkHostType.OTHER &&
        (inferredHost == LinkHostType.MEDIAFIRE ||
            inferredHost == LinkHostType.DRIVE ||
            inferredHost == LinkHostType.PIXELDRAIN ||
            inferredHost == LinkHostType.CATBOX)

    val exoPlayer = remember(resolvedStreamUrl, isExternalHost, resolvedHeaders) {
        val url = resolvedStreamUrl ?: return@remember null
        val client = if (isExternalHost) {
            externalStreamClient
        } else {
            okHttpClient.newBuilder()
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }
        val (userAgent, extraHeaders) = buildRequestHeaders(
            hostType = inferredHost,
            isNative = !isExternalHost,
            explicitHeaders = resolvedHeaders,
        )
        val dataSourceFactory = OkHttpDataSource.Factory(client)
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
                setMediaItem(buildMediaItem(url))
                setPlaybackSpeed(playbackSpeed)
                playWhenReady = autoPlay
                prepare()
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playerError = "No se pudo reproducir el stream (${error.errorCodeName}). Puedes probar el visor web."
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
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(isFullscreen) {
        val window = activity?.window
        if (activity != null && window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (activity != null && window != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PawColors.surface.copy(alpha = 0.96f))
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver",
                    tint = PawColors.textPrimary,
                )
            }
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall,
                color = PawColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (exoPlayer != null) {
                Box {
                    IconButton(onClick = { speedMenuOpen = true }) {
                        Icon(
                            Icons.Filled.Speed,
                            contentDescription = "Velocidad",
                            tint = PawColors.textPrimary,
                        )
                    }
                    DropdownMenu(expanded = speedMenuOpen, onDismissRequest = { speedMenuOpen = false }) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${speed}x" + if (playbackSpeed == speed) " ✓" else "") },
                                onClick = {
                                    playbackSpeed = speed
                                    exoPlayer.setPlaybackSpeed(speed)
                                    speedMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
            IconButton(onClick = { isFullscreen = !isFullscreen }) {
                Icon(
                    if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = "Pantalla completa",
                    tint = PawColors.textPrimary,
                )
            }
            IconButton(onClick = { onOpenInWebView(sourceUrl, displayTitle) }) {
                Icon(
                    Icons.Filled.OpenInBrowser,
                    contentDescription = "Visor web",
                    tint = PawColors.accentText,
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(PawColors.playerBg),
            contentAlignment = Alignment.Center,
        ) {
            val activeFallbackUrl = webViewFallbackUrl
            if (activeFallbackUrl != null) {
                key(attemptCounter, activeFallbackUrl) {
                    HiddenMediaFireExtractor(
                        pageUrl = activeFallbackUrl,
                        onExtracted = { extractedUrl ->
                            webViewFallbackUrl = null
                            pendingFallbackReason = null
                            val lastSegment = Uri.parse(extractedUrl).lastPathSegment.orEmpty()
                            val fileName = Uri.decode(lastSegment).takeIf { it.isNotBlank() }
                            val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
                            if (ext in MediaFireResolver.NON_VIDEO_EXT) {
                                displayTitle = fileName ?: displayTitle
                                fallbackMessage = "Este enlace es un archivo .$ext, no un video."
                                resolvedStreamUrl = null
                            } else {
                                if (!fileName.isNullOrBlank()) {
                                    displayTitle = fileName
                                }
                                resolvedHeaders = MediaFireResolver.MEDIAFIRE_HEADERS
                                resolvedStreamUrl = extractedUrl
                            }
                            isResolving = false
                        },
                        onFailed = {
                            webViewFallbackUrl = null
                            fallbackMessage = pendingFallbackReason
                                ?: "No se encontró el enlace directo automático en la página de MediaFire."
                            pendingFallbackReason = null
                            resolvedStreamUrl = null
                            isResolving = false
                        },
                    )
                }
            }

            when {
                isResolving -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = PawColors.accent, trackColor = PawColors.elevated)
                        Text(
                            text = if (webViewFallbackUrl != null) {
                                "Extrayendo enlace de MediaFire (modo web)…"
                            } else {
                                "Extrayendo enlace directo de ${inferredHost.label}…"
                            },
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }

                fallbackMessage != null || playerError != null -> {
                    val msg = fallbackMessage ?: playerError.orEmpty()
                    Surface(
                        color = PawColors.card,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodyMedium, color = PawColors.textPrimary)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = { onOpenInWebView(sourceUrl, displayTitle) },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PawColors.accent,
                                        contentColor = PawColors.onAccent,
                                    ),
                                ) {
                                    Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Visor web", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { attemptCounter++ },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PawColors.elevated,
                                        contentColor = PawColors.textPrimary,
                                    ),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reintentar", maxLines = 1, softWrap = false)
                                }
                            }
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sourceUrl)))
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.elevated,
                                    contentColor = PawColors.textMuted,
                                ),
                            ) {
                                Text("Abrir en navegador externo", maxLines = 1, softWrap = false)
                            }
                        }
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
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HiddenMediaFireExtractor(
    pageUrl: String,
    onExtracted: (String) -> Unit,
    onFailed: () -> Unit,
) {
    val normalizedUrl = remember(pageUrl) { MediaFireResolver.normalizeMediaFireUrl(pageUrl) }
    val latestOnExtracted by rememberUpdatedState(onExtracted)
    val latestOnFailed by rememberUpdatedState(onFailed)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var finished by remember(normalizedUrl) { mutableStateOf(false) }
    var webViewRef by remember(normalizedUrl) { mutableStateOf<WebView?>(null) }

    val extractJs = remember {
        """
        (function() {
          var btn = document.getElementById('downloadButton') ||
                    document.querySelector('a[aria-label="Download file"], a.popsok');
          if (btn) {
            if (btn.href && /^https?:\/\/download[a-z0-9-]*\.mediafire\.com\//i.test(btn.href)) {
              return btn.href;
            }
            var scr = btn.getAttribute('data-scrambled-url');
            if (scr) {
              try {
                var dec = atob(scr);
                if (dec && dec.indexOf('http') === 0) return dec;
              } catch (e) {}
            }
          }
          var html = (document.documentElement ? document.documentElement.innerHTML : '').replace(/\\\//g, '/');
          var m = html.match(/https?:\/\/download[a-z0-9-]*\.mediafire\.com\/[^\s"'<>\\]+/i);
          return m ? m[0] : '';
        })();
        """.trimIndent()
    }

    fun finishSuccess(url: String) {
        if (finished) return
        finished = true
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { CookieManager.getInstance().flush() }
        latestOnExtracted(url.replace("&amp;", "&"))
    }

    fun finishFailure() {
        if (finished) return
        finished = true
        mainHandler.removeCallbacksAndMessages(null)
        latestOnFailed()
    }

    LaunchedEffect(normalizedUrl) {
        mainHandler.postDelayed({ finishFailure() }, 15_000L)
    }

    DisposableEffect(normalizedUrl) {
        onDispose {
            finished = true
            mainHandler.removeCallbacksAndMessages(null)
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = Modifier
            .size(1.dp)
            .alpha(0f),
        factory = { ctx ->
            WebView(ctx).apply {
                webViewRef = this
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = MediaFireResolver.DESKTOP_USER_AGENT
                settings.setSupportMultipleWindows(false)
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                setDownloadListener { downloadUrl, _, _, _, _ ->
                    if (downloadUrl.contains("mediafire.com", ignoreCase = true)) {
                        finishSuccess(downloadUrl)
                    }
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val url = request?.url?.toString().orEmpty()
                        val host = request?.url?.host?.lowercase().orEmpty()
                        if (host.startsWith("download") && host.endsWith("mediafire.com")) {
                            finishSuccess(url)
                            return true
                        }
                        return !host.contains("mediafire.com")
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (finished || view == null) return
                        fun poll(attemptsLeft: Int) {
                            if (finished || attemptsLeft <= 0 || webViewRef == null) return
                            view.evaluateJavascript(extractJs) { raw ->
                                val cleaned = raw?.trim()
                                    ?.removeSurrounding("\"")
                                    ?.replace("\\/", "/")
                                    ?.replace("\\u0026", "&")
                                    ?.replace("&amp;", "&")
                                    .orEmpty()
                                if (cleaned.startsWith("http") && cleaned.contains("mediafire.com")) {
                                    finishSuccess(cleaned)
                                } else {
                                    mainHandler.postDelayed({ poll(attemptsLeft - 1) }, 800L)
                                }
                            }
                        }
                        poll(attemptsLeft = 12)
                    }
                }

                loadUrl(normalizedUrl)
            }
        },
    )
}
