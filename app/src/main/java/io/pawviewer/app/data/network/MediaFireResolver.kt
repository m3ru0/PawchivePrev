package io.pawviewer.app.data.network

import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

sealed interface MediaResolveResult {
    data class DirectStream(
        val streamUrl: String,
        val title: String
    ) : MediaResolveResult

    data class NotVideoFile(
        val directUrl: String,
        val fileName: String,
        val reason: String
    ) : MediaResolveResult

    data class NeedsWebView(
        val originalUrl: String,
        val reason: String
    ) : MediaResolveResult
}

object MediaFireResolver {

    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val KEY_PATH_REGEX = Regex(
        """mediafire\.com/(?:file|file_premium|view|download)/([a-zA-Z0-9]+)""",
        RegexOption.IGNORE_CASE
    )
    private val DIRECT_LINK_REGEX = Regex(
        """https?://download[a-zA-Z0-9-]*\.mediafire\.com/[^\s"'<>\\]+""",
        RegexOption.IGNORE_CASE
    )
    private val NON_VIDEO_EXT = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp",
        "zip", "rar", "7z", "tar", "gz", "pdf", "psd", "clip", "txt"
    )

    suspend fun resolve(client: OkHttpClient, url: String): MediaResolveResult =
        withContext(Dispatchers.IO) {
            val trimmed = url.trim()
            val uri = Uri.parse(trimmed)
            val host = uri.host?.lowercase().orEmpty()

            if (isDirectMediaFireHost(host)) {
                return@withContext classifyDirectUrl(trimmed, uri.lastPathSegment)
            }

            val targetUrl = normalizeMediaFireUrl(trimmed)

            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", DESKTOP_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9,es;q=0.8")
                .header("Referer", "https://www.mediafire.com/")
                .header("Upgrade-Insecure-Requests", "1")
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val finalUrl = response.request.url.toString()
                    val contentType = response.header("Content-Type")?.lowercase().orEmpty()

                    if (isDirectMediaFireHost(response.request.url.host.lowercase()) ||
                        contentType.startsWith("video/") ||
                        contentType.startsWith("application/octet-stream")
                    ) {
                        val name = Uri.parse(finalUrl).lastPathSegment
                        return@withContext classifyDirectUrl(finalUrl, name)
                    }

                    val html = response.body?.string().orEmpty()
                    if (html.isBlank()) {
                        return@withContext MediaResolveResult.NeedsWebView(
                            originalUrl = targetUrl,
                            reason = "MediaFire devolvió una respuesta vacía."
                        )
                    }

                    val doc = Jsoup.parse(html, finalUrl)

                    if (doc.selectFirst("form#form_password") != null) {
                        return@withContext MediaResolveResult.NeedsWebView(
                            originalUrl = targetUrl,
                            reason = "Este archivo de MediaFire requiere contraseña."
                        )
                    }

                    val extractedName = doc.selectFirst("div.dl-btn-label")?.attr("title")
                        ?.takeIf { it.isNotBlank() }
                        ?: doc.selectFirst("div.filename")?.text()?.takeIf { it.isNotBlank() }

                    val directUrl = extractDirectUrl(doc, html)
                    if (directUrl != null) {
                        return@withContext classifyDirectUrl(directUrl, extractedName)
                    }

                    MediaResolveResult.NeedsWebView(
                        originalUrl = targetUrl,
                        reason = "No se encontró el enlace directo automático en la página de MediaFire."
                    )
                }
            } catch (e: Exception) {
                MediaResolveResult.NeedsWebView(
                    originalUrl = targetUrl,
                    reason = "Error al consultar MediaFire: ${e.message ?: "desconocido"}"
                )
            }
        }

    fun normalizeMediaFireUrl(url: String): String {
        val key = KEY_PATH_REGEX.find(url)?.groupValues?.getOrNull(1)
        return if (!key.isNullOrBlank()) {
            "https://www.mediafire.com/file/$key/file"
        } else {
            url
        }
    }

    private fun isDirectMediaFireHost(host: String): Boolean =
        host.startsWith("download") && host.endsWith("mediafire.com")

    private fun extractDirectUrl(doc: Document, rawHtml: String): String? {
        val buttonSelectors = listOf(
            "a#downloadButton",
            "a[aria-label=\"Download file\"]",
            "a.popsok"
        )

        for (selector in buttonSelectors) {
            val el = doc.selectFirst(selector) ?: continue

            val href = el.attr("href").trim()
            if (href.startsWith("http") && DIRECT_LINK_REGEX.containsMatchIn(href)) {
                return cleanUrl(href)
            }

            val scrambled = el.attr("data-scrambled-url").trim()
            if (scrambled.isNotBlank()) {
                val decoded = runCatching {
                    String(Base64.decode(scrambled, Base64.DEFAULT), Charsets.UTF_8).trim()
                }.getOrNull()
                if (!decoded.isNullOrBlank() && decoded.startsWith("http")) {
                    return cleanUrl(decoded)
                }
            }
        }

        val unescaped = rawHtml
            .replace("\\/", "/")
            .replace("\\u002f", "/", ignoreCase = true)
            .replace("&amp;", "&")

        return DIRECT_LINK_REGEX.find(unescaped)?.value?.let(::cleanUrl)
    }

    private fun cleanUrl(url: String): String =
        url.replace("&amp;", "&").trim()

    private fun classifyDirectUrl(directUrl: String, fileName: String?): MediaResolveResult {
        val cleanName = fileName?.takeIf { it.isNotBlank() }
            ?: Uri.parse(directUrl).lastPathSegment?.takeIf { it.isNotBlank() }
            ?: "Video"
        val ext = cleanName.substringAfterLast('.', "").lowercase()

        return if (ext in NON_VIDEO_EXT) {
            MediaResolveResult.NotVideoFile(
                directUrl = directUrl,
                fileName = cleanName,
                reason = "Este enlace es un archivo .$ext, no un video."
            )
        } else {
            MediaResolveResult.DirectStream(
                streamUrl = directUrl,
                title = cleanName
            )
        }
    }
}
