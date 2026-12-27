package io.pawviewer.app.data.network

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException

sealed interface MediaResolveResult {
    data class DirectStream(
        val streamUrl: String,
        val title: String,
    ) : MediaResolveResult

    data class NotVideoFile(
        val directUrl: String,
        val fileName: String,
        val reason: String,
    ) : MediaResolveResult

    data class NeedsWebView(
        val originalUrl: String,
        val reason: String,
    ) : MediaResolveResult
}

object MediaFireResolver {
    private val DIRECT_MEDIAFIRE_REGEX =
        Regex("""https?://download\d*\.mediafire\.com/[^"'<>\s]+""", RegexOption.IGNORE_CASE)
    private val VIDEO_EXTS = setOf("mp4", "webm", "mov", "m4v", "mkv", "avi", "ogv", "m3u8")

    suspend fun resolve(client: OkHttpClient, url: String): MediaResolveResult = withContext(Dispatchers.IO) {
        val cleaned = url.trim()
        if (DIRECT_MEDIAFIRE_REGEX.matches(cleaned)) {
            val fileName = cleaned.substringAfterLast('/').substringBefore('?')
            return@withContext if (isVideoFilename(fileName)) {
                MediaResolveResult.DirectStream(cleaned, fileName)
            } else {
                MediaResolveResult.NotVideoFile(cleaned, fileName, "Este archivo no parece ser un video reproducible.")
            }
        }

        val req = Request.Builder()
            .url(cleaned)
            .header("User-Agent", PawchiveClient.MOBILE_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            .build()

        val html: String
        val finalUrl: String
        try {
            client.newCall(req).execute().use { resp ->
                if (resp.code == 403 || resp.code == 429 || resp.code == 503) {
                    return@withContext MediaResolveResult.NeedsWebView(
                        cleaned,
                        "MediaFire pidió verificación (HTTP ${resp.code}). Ábrelo en el visor integrado.",
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext MediaResolveResult.NeedsWebView(
                        cleaned,
                        "No se pudo leer la página de MediaFire (HTTP ${resp.code}).",
                    )
                }
                finalUrl = resp.request.url.toString()
                val ctype = resp.header("Content-Type").orEmpty().lowercase()
                if (ctype.startsWith("video/") || ctype.startsWith("application/octet-stream")) {
                    val fileName = finalUrl.substringAfterLast('/').substringBefore('?')
                    return@withContext MediaResolveResult.DirectStream(finalUrl, fileName)
                }
                html = resp.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            return@withContext MediaResolveResult.NeedsWebView(
                cleaned,
                "Error de red al resolver MediaFire: ${e.message ?: "desconocido"}",
            )
        }

        val doc = Jsoup.parse(html, finalUrl)

        if (doc.select("form#form_password, input[name=downloadp], .g-recaptcha, iframe[src*=captcha], #challenge-form").isNotEmpty()) {
            return@withContext MediaResolveResult.NeedsWebView(
                cleaned,
                "Este enlace requiere contraseña o captcha. Complétalo en el visor integrado.",
            )
        }

        val title = doc.selectFirst("div.dl-btn-label, div.filename, .promoDownloadName")
            ?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.title().substringBefore(" - MediaFire").trim().ifBlank { "Video de MediaFire" }

        val button = doc.selectFirst("a#downloadButton, a.input.popsok, a[aria-label*=Download]")
        val scrambled = button?.attr("data-scrambled-url")?.trim().orEmpty()
        val decodedScrambled = if (scrambled.isNotBlank()) {
            runCatching {
                String(Base64.decode(scrambled, Base64.DEFAULT), Charsets.UTF_8).trim()
            }.getOrNull()?.takeIf { it.startsWith("http") }
        } else null

        val directUrl = decodedScrambled
            ?: button?.attr("href")?.trim()?.takeIf { it.startsWith("http") && "mediafire.com" in it && it != finalUrl }
            ?: DIRECT_MEDIAFIRE_REGEX.find(html)?.value

        if (directUrl.isNullOrBlank()) {
            return@withContext MediaResolveResult.NeedsWebView(
                cleaned,
                "No se encontró el enlace directo automático en la página de MediaFire.",
            )
        }

        val candidateName = directUrl.substringAfterLast('/').substringBefore('?').ifBlank { title }
        val ext = candidateName.substringAfterLast('.', "").lowercase()
        val titleExt = title.substringAfterLast('.', "").lowercase()
        val isVideo = ext in VIDEO_EXTS || titleExt in VIDEO_EXTS || (ext.isEmpty() && titleExt.isEmpty())

        if (!isVideo) {
            return@withContext MediaResolveResult.NotVideoFile(
                directUrl = directUrl,
                fileName = title,
                reason = "El archivo (.$ext) no es un formato de video para streaming directo.",
            )
        }

        MediaResolveResult.DirectStream(streamUrl = directUrl, title = title)
    }

    private fun isVideoFilename(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in VIDEO_EXTS
    }
}
