package io.pawviewer.app.data.model

import kotlinx.serialization.Serializable

enum class SearchMode(val label: String) {
    CREATORS("Creadores"),
    POSTS("Posts"),
}

enum class SortOption(val code: String, val label: String) {
    POPULARITY("pop", "Popularidad"),
    DATE_INDEXED("new", "Indexado"),
    DATE_UPDATED("lat", "Actualizado"),
    ALPHABETICAL("tit", "Alfabético"),
    SERVICE("serv", "Servicio"),
    DATE_FAVORITED("fav", "Favorito"),
}

enum class TriStateFilter(val label: String) {
    ANY("Todos"),
    INCLUDE("Solo"),
    EXCLUDE("Excluir"),
}

enum class FavoritesFilterMode(val label: String) {
    ALL("Todos"),
    ONLY_FAVS("Solo favs de cuenta"),
    EXCLUDE_FAVS("Sin favs de cuenta"),
}

data class ExploreFilter(
    val mode: SearchMode = SearchMode.CREATORS,
    val sort: SortOption = SortOption.POPULARITY,
    val ascending: Boolean = false,
    val patreon: TriStateFilter = TriStateFilter.ANY,
    val fanbox: TriStateFilter = TriStateFilter.ANY,
    val accountFavMode: FavoritesFilterMode = FavoritesFilterMode.ALL,
)

enum class LinkHostType(val label: String, val canTryExoPlayer: Boolean) {
    DIRECT_VIDEO("VIDEO DIRECTO", true),
    MEDIAFIRE("MEDIAFIRE", true),
    MEGA("MEGA", false),
    PIXELDRAIN("PIXELDRAIN", true),
    GOFILE("GOFILE", false),
    CATBOX("CATBOX", true),
    DRIVE("GOOGLE DRIVE", true),
    OTHER("ENLACE", false),
}

enum class VideoSourceKind {
    NATIVE_VIDEO,
    EXTERNAL_LINK,
}

enum class CandidateStatus {
    PENDING,
    RESOLVING,
    READY,
    FAILED,
    NOT_VIDEO,
    UNSUPPORTED,
}

data class PostVideoCandidate(
    val id: String,
    val kind: VideoSourceKind,
    val label: String,
    val hostType: LinkHostType,
    val originalUrl: String,
    val resolvedUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val extension: String? = null,
    val status: CandidateStatus = CandidateStatus.PENDING,
    val statusMessage: String? = null,
)

data class ExternalLinkItem(
    val url: String,
    val label: String,
    val hostType: LinkHostType,
)

data class MediaImageItem(
    val url: String,
    val fallbackThumbnailUrl: String? = null,
    val name: String? = null,
    val fromZip: Boolean = false,
)

data class MediaVideoItem(
    val url: String,
    val name: String,
    val extension: String,
)

data class CreatorSummary(
    val service: String,
    val id: String,
    val name: String,
    val publicId: String?,
    val indexedMs: Long,
    val updatedMs: Long,
    val favoritedCount: Int,
) {
    val key: String get() = "$service:$id"
    val iconPath: String get() = "/icons/$service/$id"
    val serviceLabel: String get() = serviceDisplayName(service)
}

data class CreatorAnnouncement(
    val text: String,
    val addedMs: Long,
)

data class CreatorDetail(
    val summary: CreatorSummary,
    val tags: List<String>,
    val announcements: List<CreatorAnnouncement>,
    val linkedAccounts: List<CreatorSummary>,
    val hasFancards: Boolean = false,
)

data class PostSummary(
    val service: String,
    val userId: String,
    val postId: String,
    val title: String,
    val creatorName: String?,
    val previewText: String,
    val tags: List<String>,
    val dateMs: Long,
    val thumbnailPath: String,
    val imageCount: Int,
    val videoCount: Int,
    val linkCount: Int,
    val zipCount: Int,
    val favedSeq: Long = 0L,
) {
    val key: String get() = "$service:$userId:$postId"
    val serviceLabel: String get() = serviceDisplayName(service)
}

data class PostDetail(
    val summary: PostSummary,
    val contentHtml: String,
    val contentPlainText: String,
    val images: List<MediaImageItem>,
    val videos: List<MediaVideoItem>,
    val externalLinks: List<ExternalLinkItem>,
    val zipCount: Int,
    val zipImagesLoaded: Boolean,
)

data class SyncSummary(
    val creatorsSynced: Int,
    val postsSynced: Int,
    val message: String,
)

@Serializable
data class FavoritesBackup(
    val version: Int = 1,
    val exportedAtMs: Long,
    val creators: List<BackupCreator> = emptyList(),
    val posts: List<BackupPost> = emptyList(),
)

@Serializable
data class BackupCreator(
    val service: String,
    val creatorId: String,
    val name: String,
    val publicId: String? = null,
    val iconPath: String,
    val favedAtMs: Long,
)

@Serializable
data class BackupPost(
    val service: String,
    val userId: String,
    val postId: String,
    val title: String,
    val creatorName: String? = null,
    val thumbnailPath: String,
    val publishedAtMs: Long,
    val favedAtMs: Long,
    val imageCount: Int = 0,
    val videoCount: Int = 0,
    val linkCount: Int = 0,
)

fun serviceDisplayName(service: String): String = when (service.lowercase()) {
    "fanbox" -> "Pixiv Fanbox"
    "patreon" -> "Patreon"
    "subscribestar" -> "SubscribeStar"
    "dlsite" -> "DLsite"
    "onlyfans" -> "OnlyFans"
    else -> service.replaceFirstChar { it.uppercase() }
}

fun resolveMediaPath(
    path: String,
    baseUrl: String,
    imgUrl: String,
    iconUrl: String,
): String {
    if (path.isBlank()) return ""
    if (path.startsWith("http://") || path.startsWith("https://")) return path
    return when {
        path.startsWith("/thumbnail/") -> "$imgUrl$path"
        path.startsWith("/icons/") -> "$iconUrl$path"
        path.startsWith("/data/") -> "$baseUrl$path"
        path.startsWith("/") -> "$baseUrl$path"
        else -> "$baseUrl/$path"
    }
}
