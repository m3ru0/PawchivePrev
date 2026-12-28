import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HiddenMediaFireExtractor(
    pageUrl: String,
    onExtracted: (String) -> Unit,
    onFailed: () -> Unit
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
        latestOnExtracted(url.replace("&amp;", "&"))
    }

    fun finishFailure() {
        if (finished) return
        finished = true
        mainHandler.removeCallbacksAndMessages(null)
        latestOnFailed()
    }

    // Timeout de seguridad (10 s)
    LaunchedEffect(normalizedUrl) {
        mainHandler.postDelayed({ finishFailure() }, 10_000L)
    }

    DisposableEffect(normalizedUrl) {
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = Modifier.size(1.dp).alpha(0f),
        factory = { context ->
            WebView(context).apply {
                webViewRef = this
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = MediaFireResolver.DESKTOP_USER_AGENT
                settings.setSupportMultipleWindows(false)
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                // Si MediaFire dispara la descarga sola, capturamos la URL
                setDownloadListener { downloadUrl, _, _, _, _ ->
                    if (downloadUrl.contains("mediafire.com", ignoreCase = true)) {
                        finishSuccess(downloadUrl)
                    }
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString().orEmpty()
                        val host = request?.url?.host?.lowercase().orEmpty()
                        if (host.startsWith("download") && host.endsWith("mediafire.com")) {
                            finishSuccess(url)
                            return true
                        }
                        // Bloquea redirecciones a popups/anuncios fuera de MediaFire
                        return !host.contains("mediafire.com")
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (finished || view == null) return
                        fun poll(attemptsLeft: Int) {
                            if (finished || attemptsLeft <= 0) return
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
                        poll(attemptsLeft = 8)
                    }
                }

                loadUrl(normalizedUrl)
            }
        }
    )
}
