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
import io.pawviewer.app.data.network.MediaFireResolver
import io.pawviewer.app.data.network.MediaResolveResult
import io.pawviewer.app.data.network.PawchiveClient
import io.pawviewer.app.ui.theme.Charcoal
import io.pawviewer.app.ui.theme.CharcoalElevated
import io.pawviewer.app.ui.theme.Linen
import io.pawviewer.app.ui.theme.Terracotta
import io.pawviewer.app.ui.theme.TextMutedOnCharcoal
import okhttp3.OkHttpClient

private val NON_VIDEO_EXTENSIONS = setOf(
    "jpg", "jpeg", "png", "webp", "gif", "bmp",
    "zip", "rar", "7z", "tar", "gz", "pdf", "psd", "clip", "txt"
)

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

    var isResolving by remember(sourceUrl, resolveMediaFire) { mutableStateOf(resolveMediaFire) }
    var resolvedStreamUrl by remember(sourceUrl, resolveMediaFire) {
        mutableStateOf(if (resolveMediaFire) null else sourceUrl)
    }
    var displayTitle by remember(sourceUrl, initialTitle) { mutableStateOf(initialTitle) }
    var fallbackMessage by remember(sourceUrl, resolveMediaFire) { mutableStateOf<String?>(null) }
    var playerError by remember(sourceUrl, resolveMediaFire) { mutableStateOf<String?>(null) }
    var webViewFallbackUrl by remember(sourceUrl, resolveMediaFire) { mutableStateOf<String?>(null) }
    var pendingFallbackReason by remember(sourceUrl, resolveMediaFire) { mutableStateOf<String?>(null) }
    var attemptCounter by remember(sourceUrl, resolveMediaFire) { mutableIntStateOf(0) }
    var isFullscreen by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var speedMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(sourceUrl, resolveMediaFire, attemptCounter) {
        fallbackMessage = null
        playerError = null
        webViewFallbackUrl = null
        pendingFallbackReason = null

        if (!resolveMediaFire) {
            isResolving = false
            resolvedStreamUrl = sourceUrl
            return@LaunchedEffect
        }

        isResolving = true
        when (val res = MediaFireResolver.resolve(okHttpClient, sourceUrl)) {
            is MediaResolveResult.DirectStream -> {
                displayTitle = res.title
                resolvedStreamUrl = res.streamUrl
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
                if (res.reason.contains("contraseña", ignoreCase = true)) {
                    fallbackMessage = res.reason
                    resolvedStreamUrl = null
                    webViewFallbackUrl = null
                    isResolving = false
                } else {
                    pendingFallbackReason = res.reason
                    resolvedStreamUrl = null
                    webViewFallbackUrl = res.originalUrl
                    isResolving = true
                }
            }
        }
    }

    val streamClient = remember(okHttpClient) {
        okHttpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val exoPlayer = remember(resolvedStreamUrl, resolveMediaFire) {
        val url = resolvedStreamUrl ?: return@remember null
        val dataSourceFactory = OkHttpDataSource.Factory(streamClient)
            .setUserAgent(
                if (resolveMediaFire) MediaFireResolver.DESKTOP_USER_AGENT
                else PawchiveClient.MOBILE_USER_AGENT
            )
            .apply {
                if (resolveMediaFire) {
                    setDefaultRequestProperties(
                        mapOf("Referer" to "https://www.mediafire.com/")
                    )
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Charcoal.copy(alpha = 0.92f))
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Linen)
            }
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall,
                color = Linen,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (exoPlayer != null) {
                Box {
                    IconButton(onClick = { speedMenuOpen = true }) {
                        Icon(Icons.Filled.Speed, contentDescription = "Velocidad", tint = Linen)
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
                    tint = Linen,
                )
            }
            IconButton(onClick = { onOpenInWebView(sourceUrl, displayTitle) }) {
                Icon(Icons.Filled.OpenInBrowser, contentDescription = "Visor web", tint = Terracotta)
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
                            if (ext in NON_VIDEO_EXTENSIONS) {
                                displayTitle = fileName ?: displayTitle
                                fallbackMessage = "Este enlace es un archivo .$ext, no un video."
                                resolvedStreamUrl = null
                            } else {
                                if (!fileName.isNullOrBlank()) {
                                    displayTitle = fileName
                                }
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
                        CircularProgressIndicator(color = Terracotta, trackColor = CharcoalElevated)
                        Text(
                            text = if (webViewFallbackUrl != null) {
                                "Extrayendo enlace de MediaFire (modo web)…"
                            } else {
                                "Extrayendo enlace directo de MediaFire…"
                            },
                            color = Linen,
                        )
                    }
                }

                fallbackMessage != null || playerError != null -> {
                    val msg = fallbackMessage ?: playerError.orEmpty()
                    Surface(
                        color = Charcoal,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodyMedium, color = Linen)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = { onOpenInWebView(sourceUrl, displayTitle) },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Terracotta,
                                        contentColor = Linen,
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
                                        containerColor = CharcoalElevated,
                                        contentColor = Linen,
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
                                    containerColor = CharcoalElevated,
                                    contentColor = TextMutedOnCharcoal,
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
