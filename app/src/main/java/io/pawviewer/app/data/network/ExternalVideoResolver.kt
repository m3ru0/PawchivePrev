package io.pawviewer.app.data.network

import android.net.Uri
import io.pawviewer.app.data.model.LinkHostType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

object ExternalVideoResolver {

    private val VIDEO_EXT = setOf("mp4", "m3u8", "webm", "mkv", "mov", "m4v")

    private val DRIVE_FILE_PATH_REGEX = Regex(
        """drive\.google\.com/file/d/([a-zA-Z0-9_-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val DRIVE_ID_QUERY_REGEX = Regex(
        """[?&]id=([a-zA-Z0-9_-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val PIXELDRAIN_ID_REGEX = Regex(
        """pixeldrain\.com/(?:u|api/file)/([a-zA-Z0-9_-]+)""",
        RegexOption.IGNORE_CASE
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun inferHostType(url: String, fallback: LinkHostType = LinkHostType.OTHER): LinkHostType {
        val trimmed = url.trim()
        val host = Uri.parse(trimmed).host?.lowercase().orEmpty()
        val path = trimmed.substringBefore('?').substringBefore('#').lowercase()

        return when {
            host.contains("mediafire.com") -> LinkHostType.MEDIAFIRE
            host == "mega.nz" || host.endsWith(".mega.nz") || host == "mega.co.nz" -> LinkHostType.MEGA
            host.contains("drive.google.com") || host.contains("drive.usercontent.google.com") -> LinkHostType.DRIVE
            host.contains("pixeldrain.com") -> LinkHostType.PIXELDRAIN
            host.contains("gofile.io") -> LinkHostType.GOFILE
            host.contains("catbox.moe") -> LinkHostType.CATBOX
            VIDEO_EXT.any { path.endsWith(".$it") } -> LinkHostType.DIRECT_VIDEO
            else -> fallback
        }
    }

    suspend fun resolve(url: String, hintType: LinkHostType): MediaResolveResult =
        withContext(Dispatchers.IO) {
            val trimmed = url.trim()
            if (trimmed.isBlank()) {
                return@withContext MediaResolveResult.NeedsWebView(trimmed, "Enlace vacío.")
            }

            when (inferHostType(trimmed, hintType)) {
                LinkHostType.MEDIAFIRE -> MediaFireResolver.resolve(httpClient, trimmed)

                LinkHostType.DRIVE -> resolveGoogleDrive(trimmed)

                LinkHostType.PIXELDRAIN -> resolvePixeldrain(trimmed)

                LinkHostType.CATBOX -> probeDirectUrl(
                    url = trimmed,
                    headers = mapOf("User-Agent" to MediaFireResolver.DESKTOP_USER_AGENT),
                )

                LinkHostType.DIRECT_VIDEO -> probeDirectUrl(
                    url = trimmed,
                    headers = mapOf("User-Agent" to MediaFireResolver.DESKTOP_USER_AGENT),
                )

                LinkHostType.MEGA -> MediaResolveResult.NeedsWebView(
                    originalUrl = trimmed,
                    reason = "Mega cifra el video (AES-128-CTR) en el cliente; no entrega stream directo."
                )

                LinkHostType.GOFILE -> MediaResolveResult.NeedsWebView(
                    originalUrl = trimmed,
                    reason = "Gofile requiere token dinámico en navegador."
                )

                LinkHostType.OTHER -> {
                    if (hasVideoExtension(trimmed)) {
                        probeDirectUrl(
                            url = trimmed,
                            headers = mapOf("User-Agent" to MediaFireResolver.DESKTOP_USER_AGENT),
                        )
                    } else {
                        MediaResolveResult.NeedsWebView(
                            originalUrl = trimmed,
                            reason = "Enlace externo no compatible con extracción directa."
                        )
                    }
                }
            }
        }

    private fun resolveGoogleDrive(url: String): MediaResolveResult {
        if (url.contains("/drive/folders/", ignoreCase = true)) {
            return MediaResolveResult.NeedsWebView(
                originalUrl = url,
                reason = "Este enlace de Google Drive es una carpeta, no un video."
            )
        }

        val fileId = DRIVE_FILE_PATH_REGEX.find(url)?.groupValues?.getOrNull(1)
            ?: DRIVE_ID_QUERY_REGEX.find(url)?.groupValues?.getOrNull(1)
            ?: return MediaResolveResult.NeedsWebView(
                originalUrl = url,
                reason = "No se encontró el ID del archivo de Google Drive."
            )

        val cookieJar = SimpleCookieJar()
        val driveClient = httpClient.newBuilder().cookieJar(cookieJar).build()
        val initialUrl = "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
        val baseHeaders = mapOf(
            "User-Agent" to MediaFireResolver.DESKTOP_USER_AGENT,
            "Referer" to "https://drive.google.com/",
        )

        return try {
            val req = Request.Builder()
                .url(initialUrl)
                .header("User-Agent", MediaFireResolver.DESKTOP_USER_AGENT)
                .header("Referer", "https://drive.google.com/")
                .header("Range", "bytes=0-0")
                .build()

            driveClient.newCall(req).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val contentType = response.header("Content-Type")?.lowercase().orEmpty()

                if (response.isSuccessful && !isWebPageMime(contentType)) {
                    val name = MediaFireResolver.extractFileNameFromContentDisposition(
                        response.header("Content-Disposition")
                    ) ?: "Video Drive"
                    val headers = mergeCookies(baseHeaders, cookieJar.headerFor(response.request.url))
                    return MediaFireResolver.classifyDirectUrl(finalUrl, name, headers)
                }

                if (!response.isSuccessful) {
                    return MediaResolveResult.NeedsWebView(
                        originalUrl = url,
                        reason = "Google Drive respondió HTTP ${response.code}."
                    )
                }

                val html = response.body?.string().orEmpty()
                val confirmedUrl = extractDriveConfirmUrl(html, finalUrl)
                if (confirmedUrl != null) {
                    val confirmReq = Request.Builder()
                        .url(confirmedUrl)
                        .header("User-Agent", MediaFireResolver.DESKTOP_USER_AGENT)
                        .header("Referer", finalUrl)
                        .header("Range", "bytes=0-0")
                        .build()

                    driveClient.newCall(confirmReq).execute().use { confirmResp ->
                        val confirmType = confirmResp.header("Content-Type")?.lowercase().orEmpty()
                        if (confirmResp.isSuccessful && !isWebPageMime(confirmType)) {
                            val name = MediaFireResolver.extractFileNameFromContentDisposition(
                                confirmResp.header("Content-Disposition")
                            ) ?: "Video Drive"
                            val headers = mergeCookies(
                                baseHeaders,
                                cookieJar.headerFor(confirmResp.request.url)
                            )
                            return MediaFireResolver.classifyDirectUrl(
                                confirmResp.request.url.toString(),
                                name,
                                headers
                            )
                        }
                    }
                }

                val lowerHtml = html.lowercase()
                val reason = when {
                    "quota" in lowerHtml || "too many users" in lowerHtml ->
                        "Google Drive superó el límite temporal de descargas."
                    "accounts.google.com" in finalUrl.lowercase() || "sign in" in lowerHtml ->
                        "El archivo de Google Drive es privado o pide iniciar sesión."
                    else ->
                        "Google Drive no devolvió un stream de video directo."
                }
                MediaResolveResult.NeedsWebView(originalUrl = url, reason = reason)
            }
        } catch (e: Exception) {
            MediaResolveResult.NeedsWebView(
                originalUrl = url,
                reason = "Error al consultar Google Drive: ${e.message ?: "desconocido"}"
            )
        }
    }

    private fun extractDriveConfirmUrl(html: String, baseUrl: String): String? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, baseUrl)
        val form = doc.selectFirst("form#download-form")
            ?: doc.selectFirst("form[action*=\"usercontent\"]")
            ?: doc.selectFirst("form[action*=\"download\"]")
            ?: return null

        val actionUrl = form.attr("abs:action").ifBlank { baseUrl }.toHttpUrlOrNull() ?: return null
        val builder = actionUrl.newBuilder()
        form.select("input[name]").forEach { input ->
            val key = input.attr("name")
            if (key.isNotBlank()) {
                builder.setQueryParameter(key, input.attr("value"))
            }
        }
        return builder.build().toString()
    }

    private fun resolvePixeldrain(url: String): MediaResolveResult {
        if (url.contains("/l/", ignoreCase = true)) {
            return MediaResolveResult.NeedsWebView(
                originalUrl = url,
                reason = "Este enlace de Pixeldrain es una lista, no un archivo único."
            )
        }
        val id = PIXELDRAIN_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
            ?: return MediaResolveResult.NeedsWebView(
                originalUrl = url,
                reason = "No se encontró el ID del archivo de Pixeldrain."
            )

        val apiUrl = "https://pixeldrain.com/api/file/$id"
        return probeDirectUrl(
            url = apiUrl,
            headers = mapOf(
                "User-Agent" to MediaFireResolver.DESKTOP_USER_AGENT,
                "Referer" to "https://pixeldrain.com/",
            ),
            fallbackUrl = url,
        )
    }

    private fun probeDirectUrl(
        url: String,
        headers: Map<String, String>,
        fallbackUrl: String = url,
    ): MediaResolveResult = try {
        val initialResp = buildRequest(url, headers, withRange = true)
        val useFallbackPlainGet = httpClient.newCall(initialResp).execute().use { response ->
            if (response.code == 405 || response.code == 416) {
                true
            } else {
                return evaluateProbeResponse(response, headers, fallbackUrl)
            }
        }
        if (useFallbackPlainGet) {
            httpClient.newCall(buildRequest(url, headers, withRange = false)).execute().use { response ->
                evaluateProbeResponse(response, headers, fallbackUrl)
            }
        } else {
            MediaResolveResult.NeedsWebView(fallbackUrl, "No se pudo validar el enlace.")
        }
    } catch (e: Exception) {
        MediaResolveResult.NeedsWebView(
            originalUrl = fallbackUrl,
            reason = "Error al comprobar video directo: ${e.message ?: "desconocido"}"
        )
    }

    private fun evaluateProbeResponse(
        response: okhttp3.Response,
        headers: Map<String, String>,
        fallbackUrl: String,
    ): MediaResolveResult {
        if (!response.isSuccessful) {
            return MediaResolveResult.NeedsWebView(
                originalUrl = fallbackUrl,
                reason = "El servidor respondió HTTP ${response.code}."
            )
        }
        val finalUrl = response.request.url.toString()
        val contentType = response.header("Content-Type")?.lowercase().orEmpty()
        val isHls = finalUrl.substringBefore('?').lowercase().endsWith(".m3u8") ||
            contentType.contains("mpegurl")

        if (!isHls && isWebPageMime(contentType)) {
            return MediaResolveResult.NeedsWebView(
                originalUrl = fallbackUrl,
                reason = "El enlace devolvió una página web en vez de un video."
            )
        }
        val name = MediaFireResolver.extractFileNameFromContentDisposition(
            response.header("Content-Disposition")
        ) ?: Uri.parse(finalUrl).lastPathSegment
        return MediaFireResolver.classifyDirectUrl(finalUrl, name, headers)
    }

    private fun buildRequest(url: String, headers: Map<String, String>, withRange: Boolean): Request {
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        if (withRange) builder.header("Range", "bytes=0-0")
        return builder.build()
    }

    private fun isWebPageMime(contentType: String): Boolean =
        contentType.startsWith("text/html") ||
            contentType.startsWith("application/xhtml") ||
            contentType.startsWith("application/json")

    private fun hasVideoExtension(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return VIDEO_EXT.any { path.endsWith(".$it") }
    }

    private fun mergeCookies(base: Map<String, String>, cookieHeader: String?): Map<String, String> =
        if (cookieHeader.isNullOrBlank()) base else base + ("Cookie" to cookieHeader)

    private class SimpleCookieJar : CookieJar {
        private val store = mutableListOf<Cookie>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            synchronized(store) {
                cookies.forEach { incoming ->
                    store.removeAll { it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path }
                    store.add(incoming)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            synchronized(store) {
                val now = System.currentTimeMillis()
                store.removeAll { it.expiresAt < now }
                store.filter { it.matches(url) }
            }

        fun headerFor(url: HttpUrl): String? {
            val matching = loadForRequest(url)
            return if (matching.isEmpty()) null else matching.joinToString("; ") { "${it.name}=${it.value}" }
        }
    }
}
