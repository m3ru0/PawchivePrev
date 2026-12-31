package io.pawviewer.app.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.pawviewer.app.data.network.PawchiveClient
import io.pawviewer.app.ui.theme.PawColors

private const val DESKTOP_WEBVIEW_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(
    url: String,
    title: String,
    isLoginMode: Boolean,
    onBack: () -> Unit,
    onLoginDone: () -> Unit,
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(url) }
    var progress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val targetHost = remember(url) { runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() }
    val isMegaUrl = remember(url) {
        val low = url.lowercase()
        low.contains("mega.nz") || low.contains("mega.co.nz") || low.contains("mega.io")
    }

    BackHandler(enabled = customVideoView != null || webViewRef?.canGoBack() == true) {
        if (customVideoView != null) {
            customViewCallback?.onCustomViewHidden()
            customVideoView = null
            customViewCallback = null
        } else if (webViewRef?.canGoBack() == true) {
            webViewRef?.goBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.destroy()
        }
    }

    val barBg = if (PawColors.isDark) PawColors.surface else Color(0xFF28282A)
    val barFg = if (PawColors.isDark) PawColors.textPrimary else Color(0xFFF4EDDE)

    Scaffold(
        containerColor = PawColors.background,
        topBar = {
            if (customVideoView == null) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                currentUrl,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = PawColors.textMuted,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar")
                        }
                    },
                    actions = {
                        IconButton(onClick = { webViewRef?.reload() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Recargar")
                        }
                        IconButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                            }
                        }) {
                            Icon(Icons.Filled.OpenInBrowser, contentDescription = "Abrir fuera")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = PawColors.background,
                        titleContentColor = PawColors.textPrimary,
                        navigationIconContentColor = PawColors.textPrimary,
                        actionIconContentColor = PawColors.textPrimary,
                    ),
                )
            }
        },
        bottomBar = {
            if (customVideoView == null && isLoginMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(barBg)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Inicia sesión y luego pulsa Listo",
                        style = MaterialTheme.typography.bodySmall,
                        color = barFg,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            runCatching { CookieManager.getInstance().flush() }
                            onLoginDone()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PawColors.accent,
                            contentColor = PawColors.onAccent,
                        ),
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Listo y sincronizar", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (customVideoView == null && isMegaUrl) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(barBg)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "¿No abre un .zip o video grande?",
                        style = MaterialTheme.typography.bodySmall,
                        color = barFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PawColors.accent,
                            contentColor = PawColors.onAccent,
                        ),
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Abrir fuera", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            allowContentAccess = true
                            mediaPlaybackRequiresUserGesture = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            textZoom = 100
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            setSupportMultipleWindows(true)
                            javaScriptCanOpenWindowsAutomatically = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            userAgentString = if (isMegaUrl) DESKTOP_WEBVIEW_UA else PawchiveClient.MOBILE_USER_AGENT
                        }

                        setDownloadListener { downloadUrl, _, _, _, _ ->
                            if (downloadUrl.startsWith("blob:", ignoreCase = true) ||
                                downloadUrl.startsWith("data:", ignoreCase = true)
                            ) {
                                Toast.makeText(
                                    ctx,
                                    "MEGA desencripta este archivo en memoria. Usa «Abrir fuera» (Chrome o app MEGA).",
                                    Toast.LENGTH_LONG,
                                ).show()
                            } else if (downloadUrl.startsWith("http://", ignoreCase = true) ||
                                downloadUrl.startsWith("https://", ignoreCase = true)
                            ) {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
                                }
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                isLoading = true
                                if (pageUrl != null) currentUrl = pageUrl
                            }

                            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                isLoading = false
                                if (pageUrl != null) currentUrl = pageUrl
                                runCatching { CookieManager.getInstance().flush() }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val reqUri = request?.url ?: return false
                                val scheme = reqUri.scheme?.lowercase() ?: return true
                                if (scheme == "blob" || scheme == "data") {
                                    return false
                                }
                                if (scheme != "http" && scheme != "https") {
                                    return true
                                }
                                val reqHost = reqUri.host?.lowercase().orEmpty()
                                val isAllowedHost = isLoginMode ||
                                    targetHost == null ||
                                    reqHost == targetHost ||
                                    reqHost.endsWith(".$targetHost") ||
                                    reqHost.contains("mediafire.com") ||
                                    reqHost.contains("mega.nz") ||
                                    reqHost.contains("mega.co.nz") ||
                                    reqHost.contains("mega.io") ||
                                    reqHost.contains("mega.app") ||
                                    reqHost.contains("drive.google.com") ||
                                    reqHost.contains("drive.usercontent.google.com") ||
                                    reqHost.contains("pixeldrain.com") ||
                                    reqHost.contains("catbox.moe") ||
                                    reqHost.contains("gofile.io") ||
                                    reqHost.contains("cloudflare") ||
                                    reqHost.contains("hcaptcha") ||
                                    reqHost.contains("recaptcha") ||
                                    reqHost.contains("google.com") ||
                                    reqHost.contains("gstatic.com")
                                return !isAllowedHost
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?,
                            ): Boolean {
                                val parent = view ?: return false
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val tempWebView = WebView(parent.context)
                                tempWebView.webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        v: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val newUrl = request?.url?.toString()
                                        if (!newUrl.isNullOrBlank() &&
                                            (newUrl.startsWith("http://") || newUrl.startsWith("https://"))
                                        ) {
                                            parent.loadUrl(newUrl)
                                        }
                                        v?.post { v.destroy() }
                                        return true
                                    }
                                }
                                transport.webView = tempWebView
                                resultMsg.sendToTarget()
                                return true
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                customVideoView = view
                                customViewCallback = callback
                            }

                            override fun onHideCustomView() {
                                customVideoView = null
                                customViewCallback = null
                            }
                        }

                        webViewRef = this
                        loadUrl(url)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            if (isLoading && progress in 1..99 && customVideoView == null) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = PawColors.accent,
                    trackColor = PawColors.card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                )
            }

            customVideoView?.let { fsView ->
                AndroidView(
                    factory = { fsView },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                )
            }
        }
    }
}
