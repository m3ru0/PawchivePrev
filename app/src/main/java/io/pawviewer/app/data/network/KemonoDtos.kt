package io.pawviewer.app.data.network

import io.pawviewer.app.data.model.CreatorAnnouncement
import io.pawviewer.app.data.model.CreatorSummary
import io.pawviewer.app.data.model.ExternalLinkItem
import io.pawviewer.app.data.model.LinkHostType
import io.pawviewer.app.data.model.MediaImageItem
import io.pawviewer.app.data.model.MediaVideoItem
import io.pawviewer.app.data.model.PostSummary
import io.pawviewer.app.data.prefs.PostDatePref
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val JST_ZONE: ZoneId = ZoneOffset.ofHours(9)
private val CHAPTER_DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
private val VALID_IMAGE_EXTENSIONS = setOf("png", "jpg", "gif", "jpeg", "webp")
private val VALID_VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v", "mkv", "avi", "ogv")
private val POSTGRES_ARRAY_ELEMENT_REGEX = Regex("""(?:^|,)\s*(?:"((?:[^"\\]|\\.)*)"\s*|([^,]*))""")
private val POSTGRES_ESCAPE_REGEX = Regex("""\\(.)""")
private val PLAIN_URL_REGEX = Regex("""https?://[^\s<>"'\)\]]+""")

internal fun String.isImageExtension(): Boolean =
    substringAfterLast('.', "").substringBefore('?').lowercase() in VALID_IMAGE_EXTENSIONS

internal fun String.isVideoExtension(): Boolean =
    substringAfterLast('.', "").substringBefore('?').lowercase() in VALID_VIDEO_EXTENSIONS

@Serializable
data class KemonoFavoritesDto(
    val id: String,
    val service: String,
    @SerialName("faved_seq") val favedSeq: Long = 0L,
)

@Serializable
data class KemonoCreatorDto(
    val id: String,
    val name: String = "",
    val service: String,
    @SerialName("public_id") val publicId: String? = null,
    val indexed: JsonPrimitive? = null,
    val updated: JsonPrimitive? = null,
    val favorited: Int = -1,
) {
    val indexedMs: Long get() = indexed.toEpochMillis()
    val updatedMs: Long get() = updated.toEpochMillis()

    fun toSummary(): CreatorSummary = CreatorSummary(
        service = service,
        id = id,
        name = name.ifBlank { publicId ?: id },
        publicId = publicId,
        indexedMs = indexedMs,
        updatedMs = updatedMs,
        favoritedCount = favorited,
    )
}

@Serializable
data class KemonoTagDto(
    val tag: String = "",
    @SerialName("post_count") val postCount: Int = 0,
)

@Serializable
data class KemonoAnnouncementDto(
    val content: String = "",
    val added: String? = null,
) {
    fun toModel(baseUrl: String): CreatorAnnouncement {
        val text = Jsoup.parseBodyFragment(content, baseUrl).wholeText().trim()
        return CreatorAnnouncement(text = text, addedMs = added.parseKemonoDate(ZoneOffset.UTC))
    }
}

@Serializable
data class KemonoFancardDto(
    val hash: String = "",
    val ext: String = "",
    val added: String? = null,
) {
    val isValidImage: Boolean
        get() = hash.length >= 4 && ext.removePrefix(".").lowercase() in VALID_IMAGE_EXTENSIONS

    val addedMs: Long
        get() = added.parseKemonoDate(JST_ZONE)

    fun thumbnailPath(): String = "/thumbnail/data/${hash.take(2)}/${hash.substring(2, 4)}/$hash$ext"
}

@Serializable
data class KemonoPostResponseDto(
    val post: KemonoPostDto,
    val previews: List<KemonoFileDto> = emptyList(),
    val attachments: List<KemonoFileDto> = emptyList(),
) {
    val servers: Map<String, String>
        get() = (previews + attachments).mapNotNull { file ->
            val path = file.path ?: return@mapNotNull null
            val server = file.server ?: return@mapNotNull null
            path to server
        }.toMap()
}

@Serializable
data class KemonoFileDto(
    val name: String? = null,
    val path: String? = null,
    var server: String? = null,
    @SerialName("temp_url") val tempUrl: String? = null,
) {
    fun dataUrl(baseUrl: String): String =
        if (!server.isNullOrBlank()) "$server/data${path.orEmpty()}"
        else "$baseUrl/data${path.orEmpty()}"

    fun thumbnailPath(): String = "/thumbnail/data${path.orEmpty()}"

    fun resolveImageUrl(
        baseUrl: String,
        imgUrl: String,
        hasFull: Boolean?,
        fallbackToThumbnail: Boolean,
    ): String = when {
        !server.isNullOrBlank() && (hasFull != false || !fallbackToThumbnail) ->
            "$server/data${path.orEmpty()}"
        !tempUrl.isNullOrBlank() -> tempUrl.toHttpUrlOrNull()
            ?.newBuilder()
            ?.fragment(path)
            ?.build()
            ?.toString()
            ?: "$imgUrl/thumbnail/data${path.orEmpty()}"
        !path.isNullOrBlank() -> "$baseUrl/data$path"
        else -> "$imgUrl/thumbnail/data${path.orEmpty()}"
    }

    fun resolveVideoUrl(baseUrl: String): String? = when {
        !server.isNullOrBlank() && !path.isNullOrBlank() -> "$server/data$path"
        !tempUrl.isNullOrBlank() -> tempUrl
        !path.isNullOrBlank() -> "$baseUrl/data$path"
        else -> null
    }
}

@Serializable
data class KemonoPostDto(
    val id: String,
    val service: String,
    val user: String,
    val title: String? = null,
    val content: String? = null,
    val substring: String? = null,
    // Single-post returns JSON array; creator listing returns Postgres array string
    val tags: JsonElement? = null,
    val added: String? = null,
    val published: String? = null,
    val edited: String? = null,
    val file: KemonoFileDto? = null,
    val attachments: List<KemonoFileDto> = emptyList(),
    @SerialName("has_full") val hasFull: Boolean? = null,
    @SerialName("faved_seq") val favedSeq: Long = 0L,
) {
    private val allFiles: List<KemonoFileDto>
        get() = listOfNotNull(file) + attachments

    val images: List<KemonoFileDto>
        get() = allFiles
            .filter { it.path?.isImageExtension() == true }
            .distinctBy { it.path }

    val videos: List<KemonoFileDto>
        get() = allFiles
            .filter { it.path?.isVideoExtension() == true || it.name?.isVideoExtension() == true }
            .distinctBy { it.path ?: it.tempUrl ?: it.name }

    val zips: List<KemonoFileDto>
        get() = allFiles
            .filter { it.path?.endsWith(".zip", ignoreCase = true) == true }
            .distinctBy { it.path }

    fun fillServers(servers: Map<String, String>) {
        allFiles.forEach {
            if (it.server.isNullOrBlank()) {
                it.server = it.path?.let(servers::get)
            }
        }
    }

    private val zone: ZoneId
        get() = if (service == "fanbox" || service == "fantia") JST_ZONE else ZoneOffset.UTC

    fun parseDate(datePref: PostDatePref): Long {
        val dateStr = when (datePref) {
            PostDatePref.ADDED -> added ?: published ?: edited
            PostDatePref.EDITED -> edited ?: published ?: added
            PostDatePref.PUBLISHED -> published ?: added ?: edited
        }
        return dateStr.parseKemonoDate(zone)
    }

    fun displayTitle(dateMs: Long): String = title.orEmpty().trim().ifBlank {
        val dateText = if (dateMs != 0L) {
            CHAPTER_DATE_FMT.format(Instant.ofEpochMilli(dateMs).atZone(ZoneId.systemDefault()))
        } else {
            "sin fecha"
        }
        "Post del $dateText"
    }

    fun parsedTags(): List<String> = tags.parseTags().distinct()

    fun contentImageItems(baseUrl: String): List<MediaImageItem> {
        val html = content ?: return emptyList()
        val doc = Jsoup.parseBodyFragment(html, baseUrl)
        return doc.select("img").mapNotNull { img ->
            val rawSrc = img.attr("src").trim()
            if (rawSrc.isEmpty()) return@mapNotNull null
            val finalUrl = when {
                rawSrc.startsWith("http://") || rawSrc.startsWith("https://") -> rawSrc
                rawSrc.startsWith("/") -> "$baseUrl/data$rawSrc"
                else -> return@mapNotNull null
            }
            MediaImageItem(url = finalUrl, fallbackThumbnailUrl = null, name = img.attr("alt").ifBlank { null })
        }.distinctBy { it.url }
    }

    fun extractVideoItems(baseUrl: String): List<MediaVideoItem> = videos.mapNotNull { f ->
        val url = f.resolveVideoUrl(baseUrl) ?: return@mapNotNull null
        val filename = f.name?.takeIf { it.isNotBlank() }
            ?: f.path?.substringAfterLast('/')
            ?: "video.mp4"
        val ext = filename.substringAfterLast('.', "mp4").lowercase()
        MediaVideoItem(url = url, name = filename, extension = ext)
    }

    fun extractExternalLinks(baseUrl: String): List<ExternalLinkItem> {
        val raw = content ?: substring ?: return emptyList()
        val hostOfBase = baseUrl.toHttpUrlOrNull()?.host?.lowercase()
        val doc = Jsoup.parseBodyFragment(raw, baseUrl)
        val seen = LinkedHashSet<String>()
        val results = mutableListOf<ExternalLinkItem>()

        fun addCandidate(rawUrl: String, labelHint: String?) {
            val cleaned = rawUrl.trim().trimEnd('.', ',', ';', ')', ']', '>', '\'')
            val parsed = cleaned.toHttpUrlOrNull() ?: return
            if (parsed.scheme != "http" && parsed.scheme != "https") return
            val lowerHost = parsed.host.lowercase()
            if (hostOfBase != null && (lowerHost == hostOfBase || lowerHost == "img.$hostOfBase")) return
            if (!seen.add(cleaned)) return

            val hostType = classifyLinkHost(cleaned, lowerHost)
            val fallbackLabel = parsed.pathSegments.lastOrNull()?.takeIf { it.isNotBlank() }
                ?.let { android.net.Uri.decode(it) }
                ?: parsed.host
            val label = labelHint?.trim()?.takeIf { it.isNotBlank() && it.length <= 90 }
                ?: fallbackLabel
            results.add(ExternalLinkItem(url = cleaned, label = label, hostType = hostType))
        }

        for (a in doc.select("a[href]")) {
            val href = a.attr("href").trim()
            if (href.startsWith("http://") || href.startsWith("https://")) {
                addCandidate(href, a.text())
            }
        }

        val plain = doc.wholeText()
        for (m in PLAIN_URL_REGEX.findAll(plain)) {
            addCandidate(m.value, null)
        }

        return results.sortedBy {
            when (it.hostType) {
                LinkHostType.MEDIAFIRE -> 0
                LinkHostType.MEGA -> 1
                LinkHostType.DIRECT_VIDEO -> 2
                LinkHostType.CATBOX, LinkHostType.PIXELDRAIN, LinkHostType.GOFILE, LinkHostType.DRIVE -> 3
                LinkHostType.OTHER -> 4
            }
        }
    }

    fun toSummary(
        creatorName: String?,
        baseUrl: String,
        datePref: PostDatePref,
    ): PostSummary {
        val dateMs = parseDate(datePref)
        val rawBody = content ?: substring.orEmpty()
        val plainPreview = if (rawBody.isNotBlank()) {
            Jsoup.parseBodyFragment(rawBody).text().take(120)
        } else {
            ""
        }
        val thumbPath = images.firstOrNull()?.thumbnailPath()
            ?: "/icons/$service/$user"
        val links = extractExternalLinks(baseUrl)
        val textImgCount = if (content != null) {
            contentImageItems(baseUrl).size
        } else if (substring?.contains("<img") == true || substring?.contains("data-image-container") == true) {
            1
        } else {
            0
        }

        return PostSummary(
            service = service,
            userId = user,
            postId = id,
            title = displayTitle(dateMs),
            creatorName = creatorName,
            previewText = plainPreview,
            tags = parsedTags(),
            dateMs = dateMs,
            thumbnailPath = thumbPath,
            imageCount = images.size + textImgCount,
            videoCount = videos.size,
            linkCount = links.size,
            zipCount = zips.size,
            favedSeq = favedSeq,
        )
    }
}

private fun classifyLinkHost(url: String, lowerHost: String): LinkHostType {
    val pathNoQuery = url.substringBefore('?').lowercase()
    return when {
        lowerHost.contains("mediafire.com") -> LinkHostType.MEDIAFIRE
        lowerHost == "mega.nz" || lowerHost.endsWith(".mega.nz") ||
            lowerHost == "mega.co.nz" || lowerHost.endsWith(".mega.co.nz") -> LinkHostType.MEGA
        pathNoQuery.endsWith(".mp4") || pathNoQuery.endsWith(".webm") ||
            pathNoQuery.endsWith(".mov") || pathNoQuery.endsWith(".m4v") ||
            pathNoQuery.endsWith(".m3u8") || pathNoQuery.endsWith(".mkv") -> LinkHostType.DIRECT_VIDEO
        lowerHost.contains("catbox.moe") -> LinkHostType.CATBOX
        lowerHost.contains("pixeldrain.com") -> LinkHostType.PIXELDRAIN
        lowerHost.contains("gofile.io") -> LinkHostType.GOFILE
        lowerHost.contains("drive.google.com") -> LinkHostType.DRIVE
        else -> LinkHostType.OTHER
    }
}

private fun JsonElement?.parseTags(): List<String> = when (this) {
    is JsonArray -> mapNotNull { it.contentOrNullCompat()?.trim()?.takeIf(String::isNotEmpty) }
    is JsonPrimitive -> if (isString) {
        val inner = content.trim().removeSurrounding("{", "}")
        if (inner.isEmpty()) {
            emptyList()
        } else {
            POSTGRES_ARRAY_ELEMENT_REGEX.findAll(inner)
                .mapNotNull { match ->
                    val value = match.groups[1]?.value?.replace(POSTGRES_ESCAPE_REGEX, "$1")
                        ?: match.groups[2]?.value
                    value?.trim()?.takeIf(String::isNotEmpty)
                }
                .toList()
        }
    } else {
        emptyList()
    }
    else -> emptyList()
}

private fun JsonElement.contentOrNullCompat(): String? =
    (this as? JsonPrimitive)?.contentOrNull

private fun String?.parseKemonoDate(zone: ZoneId): Long {
    if (this.isNullOrBlank()) return 0L
    val trimmed = this.trim()
    runCatching { return Instant.parse(trimmed).toEpochMilli() }
    runCatching { return OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
    runCatching { return LocalDateTime.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE_TIME).atZone(zone).toInstant().toEpochMilli() }
    runCatching { return LocalDateTime.parse(trimmed.replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME).atZone(zone).toInstant().toEpochMilli() }
    return 0L
}

private fun JsonPrimitive?.toEpochMillis(): Long {
    if (this == null) return 0L
    if (isString) return content.parseKemonoDate(ZoneOffset.UTC)
    return doubleOrNull?.times(1000.0)?.toLong() ?: 0L
}
