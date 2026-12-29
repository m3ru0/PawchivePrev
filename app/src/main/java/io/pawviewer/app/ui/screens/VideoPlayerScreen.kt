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
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import io.pawviewer.app.data.model.LinkHostType
import io.pawviewer.app.data.network.ExternalVideoResolver
import io.pawviewer.app.data.network.MediaFireResolver
import io.pawviewer.app.data.network.MediaResolveResult
import io.pawviewer.app.data.network.PawchiveClient
import io.pawviewer.app.ui.theme.PawColors
import okhttp3.OkHttpClient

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

    val inferredHost = remember(sourceUrl, resolveMediaFire) {
        ExternalVideoResolver.inferHostType(
            sourceUrl,
            if (resolveMediaFire) LinkHostType.MEDIAFIRE else LinkHostType.OTHER,
        )
    }
    val shouldUseExternalResolver = remember(resolveMediaFire, inferredHost) {
        resolveMediaFire || inferredHost in setOf(
            LinkHostType.MEDIAFIRE,
            LinkHostType.DRIVE,
            LinkHostType.PIXELDRAIN,
            LinkHostType.CATBOX,
            LinkHostType.MEGA,
            LinkHostType.GOFILE,
        )
    }

    var isResolving by remember(sourceUrl, shouldUseExternalResolver) {
        mutableStateOf(shouldUseExternalResolver)
    }
    var resolvedStreamUrl by remember(sourceUrl, shouldUseExternalResolver) {
        mutableStateOf(if (shouldUseExternalResolver) null else sourceUrl)
    }
    var resolvedHeaders by remember(sourceUrl, retryNonce) { // deja los parámetros que ya tenga esa línea
        mutableStateOf(emptyMap<String, String>())
    }
    var displayTitle by remember(sourceUrl, initialTitle) { mutableStateOf(initialTitle) }
    var fallbackMessage by remember(sourceUrl, shouldUseExternalResolver) { mutableStateOf<String?>(null) }
    var playerError by remember(sourceUrl, shouldUseExternalResolver) { mutableStateOf<String?>(null) }
    var webViewFallbackUrl by remember(sourceUrl, shouldUseExternalResolver) { mutableStateOf<String?>(null) }
    var pendingFallbackReason by remember(sourceUrl, shouldUseExternalResolver) { mutableStateOf<String?>(null) }
    var attemptCounter by remember(sourceUrl, shouldUseExternalResolver) { mutableIntStateOf(0) }
    var isFullscreen by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var speedMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(sourceUrl, shouldUseExternalResolver, inferredHost, attemptCounter) {
        fallbackMessage = null
        playerError = null
        webViewFallbackUrl = null
        pendingFallbackReason = null
        resolvedHeaders = emptyMap()

        if (!shouldUseExternalResolver) {
            isResolving = false
            resolvedStreamUrl = sourceUrl
            return@LaunchedEffect
        }

        isResolving = true
        when (val res = ExternalVideoResolver.resolve(sourceUrl, inferredHost)) {
            is MediaResolveResult.DirectStream -> {
                displayTitle = res.title.ifBlank { displayTitle }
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
                val canUseHiddenExtractor = inferredHost == LinkHostType.MEDIAFIRE &&
                    !res.reason.contains("contraseña", ignoreCase = true)
                if (canUseHiddenExtractor) {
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

    val nativeStreamClient = remember(okHttpClient) {
        okHttpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
    val externalStreamClient = remember {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val exoPlayer = remember(resolvedStreamUrl, resolvedHeaders, shouldUseExternalResolver) {
        val url = resolvedStreamUrl ?: return@remember null
        val activeClient = if (shouldUseExternalResolver) externalStreamClient else nativeStreamClient
        val userAgent = resolvedHeaders["User-Agent"]
            ?: if (shouldUseExternalResolver) MediaFireResolver.DESKTOP_USER_AGENT
            else PawchiveClient.MOBILE_USER_AGENT
        val extraHeaders = resolvedHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

        val dataSourceFactory = OkHttpDataSource.Factory(activeClient)
            .setUserAgent(userAgent)
            .apply {
                if (extraHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(extraHeaders)
                }
            }
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(url))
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

    val barBg = Color(0xFF1A1A1D).copy(alpha = 0.94f)
    val barFg = Color(0xFFF0E9DB)
    val barMuted = Color(0xFFBDB4A4)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PawColors.playerBg)
            .then(
                if (isFullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(barBg)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = barFg)
            }
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall,
                color = barFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (exoPlayer != null) {
                Box {
                    IconButton(onClick = { speedMenuOpen = true }) {
                        Icon(Icons.Filled.Speed, contentDescription = "Velocidad", tint = barFg)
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
                    tint = barFg,
                )
            }
            IconButton(onClick = { onOpenInWebView(sourceUrl, displayTitle) }) {
                Icon(Icons.Filled.OpenInBrowser, contentDescription = "Visor web", tint = PawColors.accentText)
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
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
                        CircularProgressIndicator(color = PawColors.accent, trackColor = Color(0xFF2E2E33))
                        Text(
                            text = when {
                                webViewFallbackUrl != null -> "Extrayendo enlace de MediaFire (modo web)…"
                                inferredHost == LinkHostType.MEDIAFIRE -> "Extrayendo enlace directo de MediaFire…"
                                else -> "Resolviendo enlace de ${inferredHost.label}…"
                            },
                            color = barFg,
                        )
                    }
                }

                fallbackMessage != null || playerError != null -> {
                    val msg = fallbackMessage ?: playerError.orEmpty()
                    Surface(
                        color = Color(0xFF232327),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodyMedium, color = barFg)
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
                                        containerColor = Color(0xFF333338),
                                        contentColor = barFg,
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
                                    containerColor = Color(0xFF333338),
                                    contentColor = barMuted,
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
internal fun HiddenMediaFireExtractor(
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
